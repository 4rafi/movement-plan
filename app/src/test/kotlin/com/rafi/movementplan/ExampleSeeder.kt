package com.rafi.movementplan

import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.domain.date.Dates
import java.time.LocalDate
import java.time.ZoneId

/**
 * Screenshot and instrumented-test fixture. Lives in the test source set so the
 * shipped APK has no seed intent and no method that wipes the log.
 * Call it on an empty database.
 */
suspend fun seedExampleHistory(repository: MovementRepository, today: LocalDate, zone: ZoneId) {
    val anchor = Dates.weekStart(today).minusWeeks(2)
    repository.completeSetup(
        heightCm = 172.0,
        weightKg = null,
        walkTargetMin = 90,
        units = "METRIC",
        today = anchor,
    )
    repository.setGoal(68.0)
    listOf(
        56 to 76.0,
        42 to 75.2,
        28 to 74.4,
        21 to 74.0,
        11 to 73.8,
        6 to 73.1,
        3 to 72.9,
        0 to 72.4,
    ).forEach { (daysAgo, kg) ->
        val date = today.minusDays(daysAgo.toLong())
        repository.logWeight(
            Dates.iso(date),
            kg,
            date.atTime(6, 40).atZone(zone).toInstant(),
        )
    }
    for (ago in 0..4) {
        repository.toggleFast(today.minusDays(ago.toLong()))
    }
    repository.markTrainDone(today.minusDays(3))
    val week = Dates.weekStart(today)
    val previous = week.minusWeeks(1)
    val before = week.minusWeeks(2)
    repository.setWalkTarget(90, before)
    repository.addWalk(20, before.plusDays(1))
    repository.setWalkTarget(90, previous)
    listOf(0, 2, 4).forEach { offset ->
        repository.addWalk(30, previous.plusDays(offset.toLong()))
    }
    repository.setWalkTarget(90, week)
    repository.addWalk(40, week)
}
