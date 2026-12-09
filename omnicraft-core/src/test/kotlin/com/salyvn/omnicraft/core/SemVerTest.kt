package com.salyvn.omnicraft.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemVerTest {
    @Test fun `parses standard and v-prefixed versions`() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("1.2.3"))
        assertEquals(SemVer(1, 0, 0), SemVer.parse("v1.0.0"))
        assertEquals(SemVer(2, 1, 0, "beta.1"), SemVer.parse("2.1.0-beta.1+build.4"))
        assertNotNull(SemVer.parse("1.2"))
        assertNull(SemVer.parse("not-a-version"))
    }

    @Test fun `compares major minor patch and prerelease ordering`() {
        assertTrue(SemVer.isNewer("1.0.1", "1.0.0"))
        assertTrue(SemVer.isNewer("1.1.0", "1.0.9"))
        assertTrue(SemVer.isNewer("2.0.0", "1.9.9"))
        assertTrue(SemVer.isNewer("1.0.0", "1.0.0-beta.2"))
        assertTrue(SemVer.isNewer("1.0.0-beta.10", "1.0.0-beta.2"))
        assertFalse(SemVer.isNewer("1.0.0", "1.0.0"))
        assertFalse(SemVer.isNewer("0.9.9", "1.0.0"))
    }

    @Test fun `renders bounded ASCII progress bar and percentage`() {
        assertEquals("[----------]", ProgressBar.render(0, 10, 10))
        assertEquals("[#####-----]", ProgressBar.render(5, 10, 10))
        assertEquals("[##########]", ProgressBar.render(12, 10, 10))
        assertEquals(50, ProgressBar.percent(5, 10))
        assertEquals(100, ProgressBar.percent(10, 10))
    }
}
