package com.localpdf.png2pdf.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfLibraryFilterTest {

    private fun sampleItems() = listOf(
        PdfHistoryItem("1", "doc_10.pdf", "content://1", "Downloads / PNG2PDF", 4, 2000L, 100L),
        PdfHistoryItem("2", "doc_2.pdf", "content://2", "Downloads / PNG2PDF", 1, 5000L, 300L),
        PdfHistoryItem("3", "Скан_паспорт.pdf", "content://3", "Imported", 2, 1000L, 200L, isImported = true),
    )

    @Test
    fun `search filters case-insensitively across latin and cyrillic`() {
        val items = sampleItems()
        val res1 = PdfLibraryHelpers.filterAndSort(items, "паспорт", LibrarySortOrder.DATE_DESC)
        assertEquals(listOf("3"), res1.map { it.id })

        val res2 = PdfLibraryHelpers.filterAndSort(items, "DOC_", LibrarySortOrder.NAME_ASC)
        assertEquals(listOf("2", "1"), res2.map { it.id })
    }

    @Test
    fun `sort orders work as expected`() {
        val items = sampleItems()
        assertEquals(
            listOf("2", "3", "1"),
            PdfLibraryHelpers.filterAndSort(items, "", LibrarySortOrder.DATE_DESC).map { it.id },
        )
        assertEquals(
            listOf("1", "3", "2"),
            PdfLibraryHelpers.filterAndSort(items, "", LibrarySortOrder.DATE_ASC).map { it.id },
        )
        assertEquals(
            listOf("2", "1", "3"),
            PdfLibraryHelpers.filterAndSort(items, "", LibrarySortOrder.NAME_ASC).map { it.id },
        )
        assertEquals(
            listOf("2", "1", "3"),
            PdfLibraryHelpers.filterAndSort(items, "", LibrarySortOrder.SIZE_DESC).map { it.id },
        )
    }

    @Test
    fun `mergeLibraryItems deduplicates by URI and preserves non-zero page count`() {
        val stored = listOf(
            PdfHistoryItem("1", "old.pdf", "content://1", "Downloads / PNG2PDF", 7, 1234L, 100L),
            PdfHistoryItem("imp", "ext.pdf", "content://ext", "Imported", 3, 500L, 50L, isImported = true),
        )
        val scanned = listOf(
            PdfHistoryItem("ms_1", "renamed.pdf", "content://1", "Downloads / PNG2PDF", 0, 2345L, 100L),
            PdfHistoryItem("ms_2", "new.pdf", "content://2", "Downloads / PNG2PDF", 0, 999L, 300L),
        )

        val merged = PdfLibraryHelpers.mergeLibraryItems(scanned, stored)
        assertEquals(3, merged.size)
        assertEquals("ms_2", merged[0].id)
        val updatedOne = merged.first { it.uriString == "content://1" }
        assertEquals("renamed.pdf", updatedOne.fileName)
        assertEquals(7, updatedOne.pageCount)
        assertEquals(2345L, updatedOne.sizeBytes)
    }
}
