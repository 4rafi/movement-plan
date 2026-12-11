package com.rafi.movementplan.domain.walk

import java.time.LocalDate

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

    /**
     * How many of the most recent completed weeks were met at [currentTarget].
     * A missing week (a gap of more than 7 days) breaks the run, so two good
     * weeks with a skipped week between them do not count as consecutive.
     */
    fun trailingMetAt(currentTarget: Int, weeksOldestFirst: List<CompletedWeek>): Int {
        val ordered = weeksOldestFirst.sortedBy { it.weekStart }
        var count = 0
        var previous: LocalDate? = null
        for (week in ordered.asReversed()) {
            val start = runCatching { LocalDate.parse(week.weekStart) }.getOrNull() ?: break
            if (previous != null && start != previous.minusDays(7)) break
            if (week.met && week.targetMin == currentTarget) {
                count++
                previous = start
            } else {
                break
            }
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
