package com.localpdf.png2pdf.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemverCompareTest {

    @Test
    fun `detects newer major minor patch tags`() {
        assertTrue(SemverComparator.isRemoteNewer("1.0.0", "v1.0.1"))
        assertTrue(SemverComparator.isRemoteNewer("1.0.0", "v1.1.0"))
        assertTrue(SemverComparator.isRemoteNewer("1.9.9", "2.0.0"))
        assertFalse(SemverComparator.isRemoteNewer("1.0.0", "v1.0.0"))
        assertFalse(SemverComparator.isRemoteNewer("1.2.0", "v1.1.9"))
    }

    @Test
    fun `stable release beats prerelease with same version`() {
        assertTrue(SemverComparator.isRemoteNewer("1.1.0-beta.1", "v1.1.0"))
        assertFalse(SemverComparator.isRemoteNewer("1.1.0", "v1.1.0-rc.1"))
    }

    @Test
    fun `extractTagFromReleaseUrl parses github redirect locations`() {
        assertEquals(
            "v1.0.2",
            SemverComparator.extractTagFromReleaseUrl("https://github.com/LandonSny/png-to-pdf-android/releases/tag/v1.0.2"),
        )
        assertEquals(
            "v1.0.2",
            SemverComparator.extractTagFromReleaseUrl("https://github.com/LandonSny/png-to-pdf-android/releases/tag/v1.0.2/?utm=1"),
        )
        assertNull(
            SemverComparator.extractTagFromReleaseUrl("https://github.com/LandonSny/png-to-pdf-android/releases"),
        )
    }
}
