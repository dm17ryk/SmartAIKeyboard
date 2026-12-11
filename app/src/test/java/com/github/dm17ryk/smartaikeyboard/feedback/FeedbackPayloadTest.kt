package com.github.dm17ryk.smartaikeyboard.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The feedback form's body (#278): exactly the fields the relay's schema 1 takes, and nothing else. */
class FeedbackPayloadTest {
    private val id = "f1e2d3c4-b5a6-4789-8abc-def012345678"
    private val mid = "0f8fad5b-d9cb-469f-a165-70867728950e"
    private val device = FeedbackDevice("1.4.0 (build 10400)", "samsung SM-S938B", "16 (API 36)")

    @Test
    fun `a bug with every field has exactly the expected fields, in order`() {
        val message = FeedbackMessage(FeedbackKind.BUG, "Crash on paste", "It stops.", "someone@example.com", device)
        val fields = FeedbackPayload.fields(message, id, mid)!!
        assertEquals(listOf("schema", "messageId", "kind", "title", "text", "contact", "device", "installId"), fields.map { it.first })
        assertEquals(
            "{\"schema\":1,\"messageId\":\"$mid\",\"kind\":\"bug\",\"title\":\"Crash on paste\",\"text\":\"It stops.\"," +
                "\"contact\":\"someone@example.com\"," +
                "\"device\":{\"build\":\"1.4.0 (build 10400)\",\"model\":\"samsung SM-S938B\",\"android\":\"16 (API 36)\"}," +
                "\"installId\":\"$id\"}",
            FeedbackPayload.json(message, id, mid),
        )
    }

    @Test
    fun `without a contact or device those fields are left out, not sent empty`() {
        val json = FeedbackPayload.json(FeedbackMessage(FeedbackKind.IDEA, "Dark mode", "Please.", contact = "   "), id, mid)!!
        assertEquals(
            "{\"schema\":1,\"messageId\":\"$mid\",\"kind\":\"idea\",\"title\":\"Dark mode\",\"text\":\"Please.\",\"installId\":\"$id\"}",
            json,
        )
    }

    @Test
    fun `every kind has the wire name the relay takes`() {
        assertEquals(listOf("bug", "feature", "idea", "question"), FeedbackKind.entries.map { it.wire })
        FeedbackKind.entries.forEach { kind ->
            assertEquals(kind, FeedbackKind.byWire(kind.wire))
            assertTrue(FeedbackPayload.json(FeedbackMessage(kind, "t", "x"), id, mid)!!.contains("\"kind\":\"${kind.wire}\""))
        }
        assertNull(FeedbackKind.byWire("praise"))
        assertNull(FeedbackKind.byWire(null))
    }

    @Test
    fun `the device block carries only the build, the model and the Android version`() {
        val d = FeedbackDevice.of("1.4.0 (build 10400)", "samsung SM-S938B, Android 16 (API 36)")
        assertEquals(FeedbackDevice("1.4.0 (build 10400)", "samsung SM-S938B", "16 (API 36)"), d)
        val device = FeedbackPayload.fields(FeedbackMessage(FeedbackKind.BUG, "t", "x", device = d), id, mid)!!.toMap()["device"] as List<*>
        assertEquals(listOf("build", "model", "android"), device.map { (it as Pair<*, *>).first })
    }

    @Test
    fun `an empty device field is sent as unknown, as the relay needs all three`() {
        val sent = FeedbackPayload.clean(FeedbackMessage(FeedbackKind.BUG, "t", "x", device = FeedbackDevice("", " ", "16")))
        assertEquals(FeedbackDevice("unknown", "unknown", "16"), sent.device)
    }

    @Test
    fun `a message without a title or text cannot be sent`() {
        assertFalse(FeedbackPayload.isComplete(FeedbackMessage(FeedbackKind.BUG, "  ", "x")))
        assertFalse(FeedbackPayload.isComplete(FeedbackMessage(FeedbackKind.BUG, "t", "\n\t ")))
        assertNull(FeedbackPayload.json(FeedbackMessage(FeedbackKind.BUG, "", "x"), id, mid))
        assertTrue(FeedbackPayload.isComplete(FeedbackMessage(FeedbackKind.BUG, "t", "x")))
    }

    @Test
    fun `an install id the relay would refuse is not sent`() {
        val message = FeedbackMessage(FeedbackKind.QUESTION, "t", "x")
        assertNull(FeedbackPayload.json(message, "short", mid))
        assertNull(FeedbackPayload.json(message, "has space in it", mid))
        assertNull(FeedbackPayload.json(message, "a".repeat(65), mid))
    }

    @Test
    fun `a message id the relay would refuse is not sent`() {
        val message = FeedbackMessage(FeedbackKind.QUESTION, "t", "x")
        assertNull(FeedbackPayload.json(message, id, ""))
        assertNull(FeedbackPayload.json(message, id, "not-a-uuid"))
        assertNull(FeedbackPayload.json(message, id, mid.uppercase()))
        assertNull(FeedbackPayload.json(message, id, mid + "0"))
    }

    @Test
    fun `each new message id is a fresh UUID the relay takes`() {
        val ids = List(20) { FeedbackPayload.newMessageId() }
        ids.forEach { assertTrue(it, FeedbackPayload.MESSAGE_ID.matches(it)) }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `fields are cut to the relay's caps`() {
        val sent = FeedbackPayload.clean(
            FeedbackMessage(FeedbackKind.FEATURE, "t".repeat(500), "x".repeat(9000), "c".repeat(300), FeedbackDevice("b".repeat(300), "m", "a")),
        )
        assertEquals(FeedbackPayload.MAX_TITLE_CHARS, sent.title.length)
        assertEquals(FeedbackPayload.MAX_TEXT_CHARS, sent.text.length)
        assertEquals(FeedbackPayload.MAX_CONTACT_CHARS, sent.contact!!.length)
        assertEquals(FeedbackPayload.MAX_DEVICE_FIELD_CHARS, sent.device!!.build.length)
    }

    @Test
    fun `a cut never splits an emoji in half`() {
        val title = "a".repeat(FeedbackPayload.MAX_TITLE_CHARS - 1) + "😀"
        val sent = FeedbackPayload.line(title, FeedbackPayload.MAX_TITLE_CHARS)
        assertEquals("a".repeat(FeedbackPayload.MAX_TITLE_CHARS - 1), sent)
    }

    @Test
    fun `control and reordering characters go, line ends in the text stay`() {
        assertEquals("a b", FeedbackPayload.line("a\nb‮", 100))
        assertEquals("line 1\nline 2\n\tindented", FeedbackPayload.text("line 1\r\nline 2\r\tindented\u0007⁦"))
    }

    @Test
    fun `every script and emoji is kept, Typegrain is for all languages`() {
        val text = "Привет · שלום · سلام · नमस्ते · 你好 · 👩‍💻 · ZWNJ: می‌خواهم · RLM: ‏"
        val sent = FeedbackPayload.clean(FeedbackMessage(FeedbackKind.QUESTION, "שאלה", text))
        assertEquals(text, sent.text)
        assertEquals("שאלה", sent.title)
    }

    @Test
    fun `a lone surrogate becomes the replacement character`() {
        assertEquals("a�b", FeedbackPayload.line("a\uD83Db", 10))
    }
}
