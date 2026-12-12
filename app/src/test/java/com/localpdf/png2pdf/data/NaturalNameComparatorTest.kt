package com.localpdf.png2pdf.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalNameComparatorTest {

    @Test
    fun `natural sort orders numbers numerically`() {
        val input = listOf("page_10.png", "page_2.png", "page_1.png", "page_20.png", "page_3.png")
        val sorted = input.sortedWith(NaturalNameComparator)
        assertEquals(
            listOf("page_1.png", "page_2.png", "page_3.png", "page_10.png", "page_20.png"),
            sorted,
        )
    }

    @Test
    fun `sanitize removes illegal filename chars and adds pdf suffix`() {
        assertEquals("scan_01.pdf", NaturalNameComparator.ensurePdfExtension("scan:01"))
        assertEquals("document.pdf", NaturalNameComparator.ensurePdfExtension("   "))
        assertEquals("report.pdf", NaturalNameComparator.ensurePdfExtension("report.PDF"))
    }

    @Test
    fun `deduplicate appends incrementing suffix case-insensitively`() {
        val used = mutableSetOf<String>()
        assertEquals("photo.pdf", NaturalNameComparator.deduplicateFileName("photo", used))
        assertEquals("PHOTO (1).pdf", NaturalNameComparator.deduplicateFileName("PHOTO.pdf", used))
        assertEquals("photo (2).pdf", NaturalNameComparator.deduplicateFileName("photo", used))
        assertTrue(used.size == 3)
    }
}
