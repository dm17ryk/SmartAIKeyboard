package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Test

class UploadPathsTest {
    private val id = "11111111-2222-4333-8444-555555555555"

    @Test
    fun `logs go to the install's folder by day`() {
        assertEquals(
            "logs/$id/2026-12-11/20261211-120000-000.jsonl",
            UploadPaths.log(id, "2026-12-11", "20261211-120000-000.jsonl"),
        )
    }

    @Test
    fun `crash reports go to the install's folder`() {
        assertEquals("crashes/$id/crash-1000-abcd1234.txt", UploadPaths.crash(id, "crash-1000-abcd1234.txt"))
    }

    @Test
    fun `an id can never leave its folder`() {
        assertEquals("logs/___x/2026-12-11/a.jsonl", UploadPaths.log("../x", "2026-12-11", "a.jsonl"))
        assertEquals("crashes/_/a.txt", UploadPaths.crash("", "a.txt"))
    }
}
