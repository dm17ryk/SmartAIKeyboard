package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which format a user's model gets from its GGUF chat template (#327), and what each one writes. */
class ChatTemplateTest {

    @Test
    fun `each known template gets its format`() {
        val cases = mapOf(
            "{{ '<|im_start|>' + message['role'] }}{{ '<|im_end|>' }}" to ChatFormat.CHATML,
            "<|im_start|>assistant\n<think>\n\n</think>\n\n{%- if enable_thinking %}" to ChatFormat.CHATML_NO_THINK,
            "{{ '<|start_header_id|>' + message['role'] + '<|end_header_id|>' }}<|eot_id|>" to ChatFormat.LLAMA3,
            "{{ '<start_of_turn>' + role }}<end_of_turn>" to ChatFormat.GEMMA,
            "{{ '<|turn>' + role }}" to ChatFormat.GEMMA4,
            "{{ '<|user|>' }}{{ content }}<|end|>{{ '<|assistant|>' }}" to ChatFormat.PHI3,
            "<|im_start|>{{ role }}<|im_sep|>{{ content }}<|im_end|>" to ChatFormat.PHI4,
            "{{ bos_token }}{% for m in messages %}[INST] {{ m.content }} [/INST]{% endfor %}" to ChatFormat.MISTRAL,
            "[INST] <<SYS>>\n{{ system }}\n<</SYS>>" to ChatFormat.LLAMA2,
            "{{'<｜User｜>' + content}}{{'<｜Assistant｜>'}}" to ChatFormat.DEEPSEEK,
        )
        cases.forEach { (template, format) -> assertEquals(template, format, ChatFormat.forTemplate("x", template)) }
    }

    @Test
    fun `Gemma 4 keeps its own format by architecture, even without a template`() {
        assertEquals(ChatFormat.GEMMA4, ChatFormat.forTemplate("gemma4", null))
    }

    @Test
    fun `no template, or one the keyboard cannot write, is refused`() {
        assertNull(ChatFormat.forTemplate("llama", null))
        assertNull(ChatFormat.forTemplate("llama", "  "))
        assertNull(ChatFormat.forTemplate("granite", "<|start_of_role|>{{ role }}<|end_of_role|>"))
    }

    @Test
    fun `each format writes the instructions and the text, and ends where the answer starts`() {
        ChatFormat.entries.forEach { f ->
            val p = f.prompt(" Be brief. ", "Hi\n")
            assertTrue("$f: $p", p.contains("Be brief.") && p.contains("Hi"))
            assertTrue("$f puts the text after the instructions", p.indexOf("Hi") > p.indexOf("Be brief."))
        }
        assertEquals(
            "<|im_start|>system\nBe brief.<|im_end|>\n<|im_start|>user\nHi<|im_end|>\n<|im_start|>assistant\n",
            ChatFormat.CHATML.prompt("Be brief.", "Hi"),
        )
        assertTrue(ChatFormat.CHATML_NO_THINK.prompt("s", "u").endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
        assertTrue(ChatFormat.LLAMA3.prompt("s", "u").endsWith("<|start_header_id|>assistant<|end_header_id|>\n\n"))
    }

    @Test
    fun `cleaning removes each format's end marks and any thinking`() {
        assertEquals("Hello", ChatFormat.CHATML.clean("Hello<|im_end|>"))
        assertEquals("Hello", ChatFormat.CHATML_NO_THINK.clean("<think>\nplan\n</think>\n\nHello"))
        assertEquals("", ChatFormat.CHATML_NO_THINK.clean("<think>\nstill planning"))
        assertEquals("Hello", ChatFormat.LLAMA3.clean("Hello<|eot_id|>"))
        assertEquals("Hello", ChatFormat.GEMMA.clean("Hello<end_of_turn>"))
        assertEquals("Hello", ChatFormat.PHI3.clean(" Hello<|end|>"))
        assertEquals("Hello", ChatFormat.MISTRAL.clean("Hello</s>"))
        // Gemma 4 as before.
        assertEquals("answer", ChatFormat.GEMMA4.clean("<|channel>thought\nhmm<channel|>answer<turn|>"))
        // A poem keeps its lines.
        assertEquals("  one\ntwo", ChatFormat.CHATML.clean("\n  one\ntwo<|im_end|>"))
    }
}
