package com.rafi.movementplan.domain.streak

import com.rafi.movementplan.domain.date.Dates

/** Each ring keeps its own streak. Log, Fast and Train count days. Walk counts weeks. */
object Streaks {
    fun dayStreak(doneDates: Set<String>, today: String): Int {
        if (doneDates.isEmpty()) return 0
        var cursor = if (today in doneDates) today else Dates.addDays(today, -1)
        var count = 0
        while (cursor in doneDates && count < 20_000) {
            count++
            cursor = Dates.addDays(cursor, -1)
        }
        return count
    }

    data class WalkWeek(
        val weekStart: String,
        val minutes: Int,
        val targetMin: Int,
    )

    /**
     * Consecutive Monday-weeks at or above that week's stored target.
     * The current week counts only when it is already met. Otherwise the run
     * ends at the previous week.
     */
    fun walkStreak(weeks: List<WalkWeek>, todayWeekStart: String): Int {
        if (weeks.isEmpty()) return 0
        val byStart = weeks.associateBy { it.weekStart }
        val current = byStart[todayWeekStart]
        var cursor = if (current != null && current.minutes >= current.targetMin) {
            todayWeekStart
        } else {
            Dates.addDays(todayWeekStart, -7)
        }
        var count = 0
        while (count < 2_000) {
            val week = byStart[cursor] ?: break
            if (week.minutes < week.targetMin) break
            count++
            cursor = Dates.addDays(cursor, -7)
        }
        return count
    }
}
