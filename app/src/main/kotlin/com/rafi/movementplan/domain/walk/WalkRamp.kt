package com.rafi.movementplan.domain.walk

/**
 * Walk target ramp. Starts at 90 minutes a week, adds 15 after two consecutive
 * weeks at or above each week's own stored target, and stops at 150.
 * It never lowers the target by itself. A Settings override changes the live
 * target; the two-week count then starts again at that new target.
 */
object WalkRamp {
    const val START_MIN = 90
    const val STEP_MIN = 15
    const val CAP_MIN = 150
    const val WEEKS_IN_A_ROW = 2
    val STEPS = intArrayOf(90, 105, 120, 135, 150)

    data class CompletedWeek(
        val weekStart: String,
        val targetMin: Int,
        val minutes: Int,
    ) {
        val met: Boolean get() = minutes >= targetMin
    }

    fun nextTarget(
        currentTarget: Int,
        autoStepUp: Boolean,
        completedOldestFirst: List<CompletedWeek>,
    ): Int {
        if (!autoStepUp) return currentTarget
        if (currentTarget >= CAP_MIN) return currentTarget
        val ready = trailingMetAt(currentTarget, completedOldestFirst) >= WEEKS_IN_A_ROW
        if (!ready) return currentTarget
        return (currentTarget + STEP_MIN).coerceAtMost(CAP_MIN)
    }

    /** How many of the most recent completed weeks were met at [currentTarget]. */
    fun trailingMetAt(currentTarget: Int, weeksOldestFirst: List<CompletedWeek>): Int {
        var count = 0
        for (week in weeksOldestFirst.asReversed()) {
            if (week.met && week.targetMin == currentTarget) count++ else break
        }
        return count
    }

    /**
     * "Week n of 2" on the Plan card. One previously met week means this is
     * the second week of the pair. Anything else is week 1 of a new pair.
     */
    fun stepWeekIndex(trailingMetBeforeThisWeek: Int): Int =
        if (trailingMetBeforeThisWeek <= 0) 1 else 2

    fun nextStepText(currentTarget: Int, autoStepUp: Boolean): String {
        if (!autoStepUp) {
            return "Auto step-up is off. This target stays until you change it in Settings."
        }
        if (currentTarget >= CAP_MIN) {
            return "150 min a week is the top of the ramp."
        }
        val next = (currentTarget + STEP_MIN).coerceAtMost(CAP_MIN)
        return "Hit $currentTarget two weeks in a row and it steps up to $next."
    }
}
