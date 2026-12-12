package com.localpdf.png2pdf.logging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLoggerTest {

    @Test
    fun `ring buffer keeps latest MAX_MEMORY_ENTRIES`() {
        AppLogger.clear()
        val total = AppLogger.MAX_MEMORY_ENTRIES + 50
        for (i in 1..total) {
            AppLogger.info(LogTag.UI, "msg #$i")
        }
        val entries = AppLogger.entries.value
        assertEquals(AppLogger.MAX_MEMORY_ENTRIES, entries.size)
        assertTrue(entries.first().message == "msg #51")
        assertTrue(entries.last().message == "msg #$total")
        AppLogger.clear()
    }
}
