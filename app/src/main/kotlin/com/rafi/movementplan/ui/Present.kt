package com.rafi.movementplan.ui

import com.rafi.movementplan.data.db.PlanItemEntity
import com.rafi.movementplan.data.db.WalkSessionEntity
import com.rafi.movementplan.data.db.WeightEntryEntity
import com.rafi.movementplan.data.repo.StoreState
import com.rafi.movementplan.data.seed.SessionTemplate
import com.rafi.movementplan.domain.date.Dates
import com.rafi.movementplan.domain.streak.Streaks
import com.rafi.movementplan.domain.units.Units
import com.rafi.movementplan.domain.walk.WalkRamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
enum class RingKey { Log, Fast, Train, Walk }

enum class Accent { Teal, Amber }

enum class ChartRange { Month, ThreeMonths, All }

enum class DayKind { Done, Planned, Rest }

data class RingModel(
    val key: RingKey,
    val title: String,
    val status: String,
    val action: String?,
    val done: Boolean,
    val progress: Float,
    val streak: Int,
    val accent: Accent,
)

data class TodayModel(
    val eyebrow: String,
    val doneCount: Int,
    val rings: List<RingModel>,
    val upNextTitle: String,
    val upNextDetail: String,
    val bodyLine: String?,
)

data class ExerciseRow(
    val id: String,
    val title: String,
    val dose: String,
    val body: String,
    val exerciseId: String? = null,
)

data class NoteCard(val title: String, val body: String)

data class TrainModel(
    val kicker: String,
    val heroTitle: String,
    val heroDetail: String,
    val exercises: List<ExerciseRow>,
    val library: List<ExerciseRow>,
    val notes: List<NoteCard>,
    val seatedCore: Boolean = false,
)

data class TrackEntry(
    val whenLabel: String,
    val weight: String,
    val change: String,
    val down: Boolean,
)

data class TrackModel(
    val weightValue: String?,
    val weightUnit: String,
    val bmi: String?,
    val since: String?,
    val toGoal: String?,
    val points: List<Pair<Long, Double>>,
    val goal: Double?,
    val goalLabel: String?,
    val entries: List<TrackEntry>,
    val empty: Boolean,
)

data class DayCell(
    val date: LocalDate,
    val letter: String,
    val number: String,
    val today: Boolean,
    val kind: DayKind,
    val title: String,
    val detail: String,
)

data class PlanModel(
    val programWeek: Int,
    val days: List<DayCell>,
    val selected: DayCell,
    val target: Int,
    val stepIndex: Int,
    val stepText: String,
    val extras: List<NoteCard>,
)

object Schedule {
    fun sessionKey(date: LocalDate): String = when (date.dayOfWeek) {
        java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.FRIDAY -> "seated_core"
        java.time.DayOfWeek.WEDNESDAY -> "seated_stability"
        java.time.DayOfWeek.TUESDAY -> "resistance_upper"
        java.time.DayOfWeek.THURSDAY -> "resistance_lower"
        java.time.DayOfWeek.SATURDAY -> "digestion"
        else -> "walk_easy"
    }

    fun segmentFor(date: LocalDate): String = when (sessionKey(date)) {
        "resistance_upper", "resistance_lower", "resistance_full" -> "resistance"
        "digestion" -> "digestion"
        "walk", "walk_easy" -> "walk"
        else -> "seated_core"
    }

    fun sessionForSegment(segment: String, date: LocalDate): String = when (segment) {
        "resistance" -> when (date.dayOfWeek) {
            java.time.DayOfWeek.THURSDAY -> "resistance_lower"
            java.time.DayOfWeek.SATURDAY -> "resistance_full"
            else -> "resistance_upper"
        }
        "digestion" -> "digestion"
        "walk" -> if (date.dayOfWeek == java.time.DayOfWeek.SUNDAY) "walk_easy" else "walk"
        else -> if (date.dayOfWeek == java.time.DayOfWeek.WEDNESDAY) "seated_stability" else "seated_core"
    }
}

object Present {
    fun today(state: StoreState, today: LocalDate, zone: ZoneId): TodayModel {
        val iso = Dates.iso(today)
        val units = state.settings.units
        val latest = latestWeight(state.weights)
        val todayWeight = state.weights.filter { it.localDate == iso }.maxByOrNull { it.recordedAtEpochMs }
        val fast = state.dailies.any { it.localDate == iso && it.fasted }
        val train = state.dailies.any { it.localDate == iso && it.trainDone }
        val week = Dates.weekStart(today)
        val minutes = minutesIn(state.walks, week)
        val target = targetFor(state, week)
        val walkDone = minutes >= target
        val session = sessionOn(state, today)
        val rings = listOf(
            RingModel(
                key = RingKey.Log,
                title = "Log",
                status = if (todayWeight != null) {
                    Units.formatWeight(todayWeight.weightKg, units) + " logged"
                } else {
                    "Nothing logged yet"
                },
                action = if (todayWeight == null) "Log" else null,
                done = todayWeight != null,
                progress = if (todayWeight != null) 1f else 0f,
                streak = Streaks.dayStreak(state.weights.map { it.localDate }.toSet(), iso),
                accent = Accent.Teal,
            ),
            RingModel(
                key = RingKey.Fast,
                title = "Fast",
                status = if (fast) "Fasted today" else "Not marked",
                action = if (fast) null else "Mark fast",
                done = fast,
                progress = if (fast) 1f else 0f,
                streak = Streaks.dayStreak(state.dailies.filter { it.fasted }.map { it.localDate }.toSet(), iso),
                accent = Accent.Amber,
            ),
            RingModel(
                key = RingKey.Train,
                title = "Train",
                status = if (train) "Session done" else session.title + " · " + session.detail.substringAfter("· ", session.detail),
                action = if (train) null else "Start",
                done = train,
                progress = if (train) 1f else 0f,
                streak = Streaks.dayStreak(state.dailies.filter { it.trainDone }.map { it.localDate }.toSet(), iso),
                accent = Accent.Teal,
            ),
            RingModel(
                key = RingKey.Walk,
                title = "Walk",
                status = "$minutes / $target min this week",
                action = if (walkDone) null else "Add walk",
                done = walkDone,
                progress = if (target == 0) 0f else (minutes.toFloat() / target).coerceIn(0f, 1f),
                streak = walkStreak(state, week),
                accent = Accent.Teal,
            ),
        )
        val nextDate = if (train) today.plusDays(1) else today
        val next = sessionOn(state, nextDate)
        val height = state.settings.heightCm
        val body = when {
            latest != null && height != null -> {
                val bmi = Units.bmi(latest.weightKg, height)
                Units.formatHeight(height, units) + " · " + Units.formatWeight(latest.weightKg, units) +
                    (bmi?.let { " · BMI " + Units.formatBmi(it) } ?: "")
            }
            height != null -> Units.formatHeight(height, units)
            else -> null
        }
        return TodayModel(
            eyebrow = Dates.eyebrow(today),
            doneCount = rings.count { it.done },
            rings = rings,
            upNextTitle = next.title,
            upNextDetail = "Week ${programWeek(state, today)} · ${next.detail}",
            bodyLine = body,
        )
    }

    fun train(state: StoreState, today: LocalDate, segment: String): TrainModel {
        val key = Schedule.sessionForSegment(segment, today)
        val session = state.sessions[key] ?: sessionOn(state, today)
        val byId = state.plan.associateBy { it.id }
        val exercises = session.itemIds.mapNotNull { id -> byId[id]?.toRow() }
        val category = categoryOf(key)
        val inSession = session.itemIds.toSet()
        val library = state.plan
            .filter { it.category == category && it.exerciseId != null && it.id !in inSession }
            .map { it.toRow() }
        val notes = state.plan
            .filter { it.category == category && it.exerciseId == null }
            .map { NoteCard(it.title, it.body) }
        return TrainModel(
            kicker = "Today · week ${programWeek(state, today)}",
            heroTitle = session.title,
            heroDetail = session.detail,
            exercises = exercises,
            library = library,
            notes = notes,
            seatedCore = category == "seated_core",
        )
    }

    fun track(state: StoreState, today: LocalDate, zone: ZoneId, range: ChartRange): TrackModel {
        val units = state.settings.units
        val sorted = state.weights.sortedWith(compareBy({ it.recordedAtEpochMs }, { it.id }))
        if (sorted.isEmpty()) {
            return TrackModel(
                weightValue = null,
                weightUnit = Units.weightSuffix(units),
                bmi = null,
                since = null,
                toGoal = null,
                points = emptyList(),
                goal = null,
                goalLabel = null,
                entries = emptyList(),
                empty = true,
            )
        }
        val latest = sorted.last()
        val first = sorted.first()
        val height = state.settings.heightCm
        val bmi = height?.let { Units.bmi(latest.weightKg, it) }
        val sinceDelta = latest.weightKg - first.weightKg
        val since = Units.formatSignedWeight(sinceDelta, units) + " " + Units.weightSuffix(units) +
            " since " + Dates.monthDay(LocalDate.parse(first.localDate))
        val goalKg = state.settings.goalWeightKg
        val toGoal = goalKg?.let { goal ->
            val gap = Units.round1(
                if (units == Units.IMPERIAL) Units.kgToLb(latest.weightKg - goal) else latest.weightKg - goal,
            )
            val number = String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(gap))
            val unit = Units.weightSuffix(units)
            when {
                gap > 0.05 -> "$number $unit to goal"
                gap < -0.05 -> "$number $unit under goal"
                else -> "At goal"
            }
        }
        val cutoff = when (range) {
            ChartRange.Month -> today.minusDays(30)
            ChartRange.ThreeMonths -> today.minusDays(90)
            ChartRange.All -> LocalDate.MIN
        }
        val shown = sorted.filter { !LocalDate.parse(it.localDate).isBefore(cutoff) }.ifEmpty { sorted.takeLast(1) }
        val points = shown.map { it.recordedAtEpochMs to displayKg(it.weightKg, units) }
        val goalDisplay = goalKg?.let { displayKg(it, units) }
        val entries = sorted.takeLast(6).asReversed().map { entry ->
            val newerIndex = sorted.indexOf(entry)
            val previous = sorted.getOrNull(newerIndex - 1)
            val deltaKg = if (previous == null) 0.0 else entry.weightKg - previous.weightKg
            val whenLabel = if (entry.localDate == Dates.iso(today)) {
                "Today, " + Dates.clock(Instant.ofEpochMilli(entry.recordedAtEpochMs), zone)
            } else {
                Dates.entryDate(LocalDate.parse(entry.localDate))
            }
            TrackEntry(
                whenLabel = whenLabel,
                weight = Units.formatWeight(entry.weightKg, units),
                change = Units.formatSignedWeight(deltaKg, units),
                down = deltaKg < 0.0,
            )
        }
        return TrackModel(
            weightValue = Units.formatWeightValue(latest.weightKg, units),
            weightUnit = Units.weightSuffix(units),
            bmi = bmi?.let { "BMI " + Units.formatBmi(it) },
            since = since,
            toGoal = toGoal,
            points = points,
            goal = goalDisplay,
            goalLabel = goalKg?.let { "Goal " + Units.formatWeight(it, units) },
            entries = entries,
            empty = false,
        )
    }

    fun plan(state: StoreState, today: LocalDate, selected: LocalDate): PlanModel {
        val week = Dates.weekStart(today)
        val days = (0L..6L).map { offset ->
            val date = week.plusDays(offset)
            val iso = Dates.iso(date)
            val sunday = date.dayOfWeek == java.time.DayOfWeek.SUNDAY
            val train = state.dailies.any { it.localDate == iso && it.trainDone }
            val walked = state.walks.any { it.localDate == iso && it.minutes > 0 }
            val kind = when {
                sunday && !train && !walked -> DayKind.Rest
                train || walked -> DayKind.Done
                else -> DayKind.Planned
            }
            val session = sessionOn(state, date)
            DayCell(
                date = date,
                letter = Dates.weekdayLetter(date),
                number = Dates.dayNumber(date),
                today = date == today,
                kind = kind,
                title = if (sunday && kind == DayKind.Rest) "Rest" else session.title,
                detail = if (sunday && kind == DayKind.Rest) {
                    "Rest, an easy walk, or water walking"
                } else {
                    session.detail
                },
            )
        }
        val target = targetFor(state, week)
        val trailing = WalkRamp.trailingMetAt(target, completedBefore(state, week))
        val extras = state.plan
            .filter { it.category == "progression" || it.category == "safety" || it.category == "weekly" }
            .map { NoteCard(it.title, it.body) }
        return PlanModel(
            programWeek = programWeek(state, today),
            days = days,
            selected = days.firstOrNull { it.date == selected } ?: days.first { it.today },
            target = target,
            stepIndex = WalkRamp.stepWeekIndex(trailing),
            stepText = WalkRamp.nextStepText(target, state.settings.autoStepUp),
            extras = extras,
        )
    }

    private fun displayKg(kg: Double, units: String): Double =
        if (units == Units.IMPERIAL) Units.kgToLb(kg) else kg

    private fun latestWeight(weights: List<WeightEntryEntity>): WeightEntryEntity? =
        weights.maxWithOrNull(compareBy({ it.recordedAtEpochMs }, { it.id }))

    private fun minutesIn(walks: List<WalkSessionEntity>, week: LocalDate): Int {
        val end = week.plusDays(7)
        return walks.filter { entry ->
            val date = LocalDate.parse(entry.localDate)
            !date.isBefore(week) && date.isBefore(end)
        }.sumOf { it.minutes }
    }

    private fun targetFor(state: StoreState, week: LocalDate): Int {
        val iso = Dates.iso(week)
        return state.weekTargets.firstOrNull { it.weekStart == iso }?.targetMin
            ?: state.settings.weeklyWalkTargetMin
    }

    private fun walkStreak(state: StoreState, week: LocalDate): Int {
        val weeks = state.weekTargets.map { row ->
            val start = LocalDate.parse(row.weekStart)
            Streaks.WalkWeek(row.weekStart, minutesIn(state.walks, start), row.targetMin)
        }
        return Streaks.walkStreak(weeks, Dates.iso(week))
    }

    private fun completedBefore(state: StoreState, week: LocalDate): List<WalkRamp.CompletedWeek> {
        val iso = Dates.iso(week)
        return state.weekTargets
            .filter { it.weekStart < iso }
            .map { row ->
                val start = LocalDate.parse(row.weekStart)
                WalkRamp.CompletedWeek(row.weekStart, row.targetMin, minutesIn(state.walks, start))
            }
    }

    private fun programWeek(state: StoreState, today: LocalDate): Int {
        val anchor = state.settings.planAnchorWeek?.let { runCatching { Dates.parse(it) }.getOrNull() }
        return Dates.programWeek(anchor, today)
    }

    private fun sessionOn(state: StoreState, date: LocalDate): SessionTemplate {
        val key = Schedule.sessionKey(date)
        return state.sessions[key] ?: SessionTemplate(key, "Session", "Easy pace", emptyList())
    }

    private fun categoryOf(sessionKey: String): String = when (sessionKey) {
        "resistance_upper", "resistance_lower", "resistance_full" -> "resistance"
        "digestion" -> "digestion"
        "walk", "walk_easy" -> "walk"
        else -> "seated_core"
    }

    private fun PlanItemEntity.toRow() = ExerciseRow(
        id = id,
        title = title,
        dose = listOfNotNull(reps, tempo).filter { it.isNotBlank() }.joinToString(" · "),
        body = body,
        exerciseId = exerciseId,
    )
}
