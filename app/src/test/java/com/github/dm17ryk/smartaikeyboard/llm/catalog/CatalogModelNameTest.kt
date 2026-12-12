package com.github.dm17ryk.smartaikeyboard.llm.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

/** The names the catalogue shows for a repository (#327). */
class CatalogModelNameTest {

    @Test fun `the GGUF ending goes and dashes become spaces`() {
        assertEquals("Qwen2.5 1.5B Instruct", CatalogModel.displayName("Qwen2.5-1.5B-Instruct-GGUF"))
    }

    @Test fun `a re-uploader's org prefix goes`() {
        assertEquals("Phi 4 mini instruct", CatalogModel.displayName("microsoft_Phi-4-mini-instruct-GGUF"))
        assertEquals("Llama 3.2 3B Instruct", CatalogModel.displayName("meta-llama_Llama-3.2-3B-Instruct-GGUF"))
        assertEquals("gemma 3 4b it", CatalogModel.displayName("google_gemma-3-4b-it-GGUF"))
    }

    @Test fun `an underscore later in the name stays a space`() {
        assertEquals("Mistral 7B v0.3 Q4 test", CatalogModel.displayName("Mistral-7B-v0.3_Q4_test"))
        assertEquals("phi 2 tuned", CatalogModel.displayName("phi-2_tuned"))
    }

    @Test fun `a name that is only a prefix is kept`() {
        assertEquals("gguf", CatalogModel.displayName("gguf"))
    }
}
