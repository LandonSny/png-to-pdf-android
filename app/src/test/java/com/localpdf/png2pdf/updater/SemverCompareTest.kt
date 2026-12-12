package com.localpdf.png2pdf.updater

import org.junit.Assert.assertFalse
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
}
