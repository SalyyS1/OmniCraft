package com.salyvn.omnicraft.core

import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

/** Names the daily and weekly craft counters and decides which of them can no longer affect a limit. */
object UsagePeriods {
    const val DAILY = "daily"
    const val WEEKLY = "weekly"
    private val weekKey = Regex("""(\d{1,6})-(\d{1,2})""")

    fun day(date: LocalDate): String = date.toString()

    fun week(date: LocalDate): String {
        val fields = WeekFields.of(Locale.US)
        return "${date.get(fields.weekBasedYear())}-${date.get(fields.weekOfWeekBasedYear())}"
    }

    /** Only days and weeks before the current one are expired. Unknown names and future dates are kept. */
    fun isExpired(period: String, key: String, today: LocalDate): Boolean = when (period) {
        DAILY -> runCatching { LocalDate.parse(key) }.getOrNull()?.isBefore(today) == true
        WEEKLY -> weekOrder(key)?.let { it < weekOrder(week(today))!! } == true
        else -> false
    }

    private fun weekOrder(key: String): Int? {
        val (year, week) = weekKey.matchEntire(key)?.destructured ?: return null
        return year.toInt() * 100 + week.toInt()
    }
}
