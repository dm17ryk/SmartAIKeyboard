package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestIdsTest {
    @Test
    fun `two clients never get the same request id`() {
        // The style panel's client and the Translate panel's client take ids in turn, as each one starts
        // its first request: before, both started at 1.
        val style = List(50) { RequestIds.next() }
        val translate = List(50) { RequestIds.next() }
        assertEquals(100, (style + translate).toSet().size)
    }

    @Test
    fun `ids are positive, so none is taken for no request`() {
        repeat(100) { assertTrue(RequestIds.next() > 0) }
    }
}
