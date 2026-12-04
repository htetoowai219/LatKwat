package me.htetoowai.latkwat.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionTest {

    @Test
    fun `parses optional v prefix and optional patch component`() {
        assertEquals(ReleaseVersion(0, 4, 1), ReleaseVersion.parse("v0.4.1"))
        assertEquals(ReleaseVersion(0, 4, 1), ReleaseVersion.parse("0.4.1"))
        assertEquals(ReleaseVersion(1, 2, 0), ReleaseVersion.parse("V1.2"))
        assertEquals(ReleaseVersion(0, 10, 0), ReleaseVersion.parse("  v0.10.0  "))
    }

    @Test
    fun `rejects non-semver tags such as dictionary pack tags and prereleases`() {
        assertNull(ReleaseVersion.parse("dict-ja-v1"))
        assertNull(ReleaseVersion.parse("v0.4.1-beta.1"))
        assertNull(ReleaseVersion.parse("release-2026"))
        assertNull(ReleaseVersion.parse(""))
        assertNull(ReleaseVersion.parse("v1"))
    }

    @Test
    fun `compares versions numerically rather than lexicographically`() {
        val v040 = ReleaseVersion.parse("0.4.0")!!
        val v041 = ReleaseVersion.parse("v0.4.1")!!
        val v0100 = ReleaseVersion.parse("v0.10.0")!!

        assertTrue(v041.isNewerThan("0.4.0"))
        assertTrue(v0100.isNewerThan("0.4.0"))
        assertTrue(v0100 > v041)
        assertFalse(v040.isNewerThan("0.4.0"))
        assertFalse(ReleaseVersion.parse("v0.3.9")!!.isNewerThan("0.4.0"))
    }
}
