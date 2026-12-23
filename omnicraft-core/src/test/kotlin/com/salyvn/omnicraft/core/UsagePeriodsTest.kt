package com.salyvn.omnicraft.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsagePeriodsTest {
    private val today = LocalDate.of(2026, 12, 23)

    @Test
    fun `only days before today are expired`() {
        assertTrue(UsagePeriods.isExpired("daily", "2026-12-22", today))
        assertFalse(UsagePeriods.isExpired("daily", "2026-12-23", today))
        assertFalse(UsagePeriods.isExpired("daily", "2026-12-24", today))
    }

    @Test
    fun `only weeks before the current one are expired`() {
        assertEquals("2026-52", UsagePeriods.week(today))
        assertTrue(UsagePeriods.isExpired("weekly", "2026-51", today))
        assertTrue(UsagePeriods.isExpired("weekly", "2026-9", today))
        assertFalse(UsagePeriods.isExpired("weekly", "2026-52", today))
        assertFalse(UsagePeriods.isExpired("weekly", "2027-1", today))
    }

    @Test
    fun `the week that crosses new year stays current until it ends`() {
        val beforeNewYear = LocalDate.of(2026, 12, 31)
        val key = UsagePeriods.week(beforeNewYear)

        assertEquals("2027-1", key)
        assertTrue(UsagePeriods.isExpired("weekly", "2026-52", beforeNewYear))
        assertFalse(UsagePeriods.isExpired("weekly", key, LocalDate.of(2027, 1, 2)))
        assertTrue(UsagePeriods.isExpired("weekly", key, LocalDate.of(2027, 1, 3)))
    }

    @Test
    fun `names that are not counters are kept`() {
        assertFalse(UsagePeriods.isExpired("monthly", "2020-01-01", today))
        assertFalse(UsagePeriods.isExpired("daily", "sword", today))
        assertFalse(UsagePeriods.isExpired("weekly", "sword", today))
    }
}
