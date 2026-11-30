package com.rafi.movementplan.widget

data class TodaySnapshot(
    val date: String,
    val weekStart: String,
    val logDone: Boolean,
    val fastDone: Boolean,
    val trainDone: Boolean,
    val walkMin: Int,
    val walkTargetMin: Int,
) {
    /**
     * A new local day clears Log, Fast, and Train. Walk minutes stay until
     * [weekStart] is no longer the Monday of [todayWeekStart].
     */
    fun forToday(today: String, todayWeekStart: String): TodaySnapshot {
        val effectiveWeek = if (DATE.matches(weekStart)) weekStart else weekStartFromIso(date)
        val sameDay = date == today
        val sameWeek = effectiveWeek == todayWeekStart
        if (sameDay && sameWeek) return this
        return copy(
            date = today,
            weekStart = if (sameWeek) effectiveWeek else todayWeekStart,
            logDone = sameDay && logDone,
            fastDone = sameDay && fastDone,
            trainDone = sameDay && trainDone,
            walkMin = if (sameWeek) walkMin.coerceAtLeast(0) else 0,
            walkTargetMin = walkTargetMin.coerceAtLeast(1),
        )
    }

    companion object {
        const val DEFAULT_TARGET_MIN = 90

        fun empty(today: String, weekStart: String) = TodaySnapshot(
            date = today,
            weekStart = weekStart,
            logDone = false,
            fastDone = false,
            trainDone = false,
            walkMin = 0,
            walkTargetMin = DEFAULT_TARGET_MIN,
        )
    }
}

private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

internal fun weekStartFromIso(iso: String): String {
    if (!DATE.matches(iso)) return iso
    val date = java.time.LocalDate.parse(iso)
    val daysFromMonday = (date.dayOfWeek.value + 6) % 7
    return date.minusDays(daysFromMonday.toLong()).toString()
}
