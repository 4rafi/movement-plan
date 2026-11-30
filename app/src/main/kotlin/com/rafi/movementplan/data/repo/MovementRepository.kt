package com.rafi.movementplan.data.repo

import android.content.Context
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.db.DailyRecordEntity
import com.rafi.movementplan.data.db.PlanItemEntity
import com.rafi.movementplan.data.db.SettingsEntity
import com.rafi.movementplan.data.db.WalkSessionEntity
import com.rafi.movementplan.data.db.WeeklyWalkTargetEntity
import com.rafi.movementplan.data.db.WeightEntryEntity
import com.rafi.movementplan.data.legacy.LegacyDataCleaner
import com.rafi.movementplan.data.seed.PlanSeedLoader
import com.rafi.movementplan.data.seed.SessionTemplate
import com.rafi.movementplan.domain.date.Dates
import com.rafi.movementplan.domain.walk.WalkRamp
import com.rafi.movementplan.widget.TodaySnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StoreState(
    val ready: Boolean,
    val settings: SettingsEntity,
    val dailies: List<DailyRecordEntity>,
    val weights: List<WeightEntryEntity>,
    val walks: List<WalkSessionEntity>,
    val weekTargets: List<WeeklyWalkTargetEntity>,
    val plan: List<PlanItemEntity>,
    val sessions: Map<String, SessionTemplate>,
)

fun interface WidgetRefresh {
    suspend fun onSnapshot(snapshot: TodaySnapshot)
}

class MovementRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val widgetRefresh: WidgetRefresh = WidgetRefresh { },
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Instant = { Instant.now() },
) {
    private val gate = Mutex()

    private fun deviceToday(): LocalDate = Dates.today(zone, clock())
    private val sessions = MutableStateFlow<Map<String, SessionTemplate>>(emptyMap())

    fun observe(): Flow<StoreState> = combine(
        combine(
            db.settings().observe(),
            db.dailies().observe(),
            db.weights().observe(),
        ) { settings, dailies, weights ->
            Triple(settings, dailies, weights)
        },
        combine(
            db.walks().observe(),
            db.weekTargets().observe(),
            db.plan().observe(),
        ) { walks, targets, plan ->
            Triple(walks, targets, plan)
        },
        sessions,
    ) { first, second, sessionMap ->
        val settings = first.first
        StoreState(
            ready = settings != null,
            settings = settings ?: SettingsEntity(),
            dailies = first.second,
            weights = first.third,
            walks = second.first,
            weekTargets = second.second,
            plan = second.third.filter { it.enabled },
            sessions = sessionMap,
        )
    }

    suspend fun prepare(today: LocalDate = deviceToday()) {
        gate.withLock {
            ensureSettings()
            clearLegacyOnce()
            syncPlan()
            ensureCurrentWeekLocked(today)
        }
        pushWidget(today)
    }

    /** Runs [block] under the write lock, then refreshes the widget after the lock is released. */
    private suspend fun <T> locked(block: suspend () -> T): T {
        val value = gate.withLock { block() }
        pushWidget()
        return value
    }

    private suspend fun pushWidget(today: LocalDate = deviceToday()) {
        val snapshot = todaySnapshot(today)
        runCatching { widgetRefresh.onSnapshot(snapshot) }
    }

    suspend fun todaySnapshot(today: LocalDate = deviceToday()): TodaySnapshot {
        val iso = Dates.iso(today)
        val week = Dates.iso(Dates.weekStart(today))
        ensureCurrentWeek(today)
        val daily = db.dailies().get(iso)
        val end = Dates.iso(Dates.parse(week).plusDays(7))
        val minutes = db.walks().minutesBetween(week, end)
        val target = db.weekTargets().get(week)?.targetMin
            ?: db.settings().get()?.weeklyWalkTargetMin
            ?: WalkRamp.START_MIN
        return TodaySnapshot(
            date = iso,
            weekStart = week,
            logDone = db.weights().countOn(iso) > 0,
            fastDone = daily?.fasted == true,
            trainDone = daily?.trainDone == true,
            walkMin = minutes.coerceAtLeast(0),
            walkTargetMin = target.coerceAtLeast(1),
        )
    }

    suspend fun completeSetup(
        heightCm: Double,
        weightKg: Double?,
        walkTargetMin: Int,
        units: String,
        today: LocalDate = deviceToday(),
        now: Instant = clock(),
    ) = locked {
        val settings = ensureSettings()
        val target = walkTargetMin.coerceIn(1, 600)
        val week = Dates.iso(Dates.weekStart(today))
        db.settings().upsert(
            settings.copy(
                heightCm = heightCm,
                units = units,
                weeklyWalkTargetMin = target,
                setupComplete = true,
                planAnchorWeek = settings.planAnchorWeek ?: week,
                theme = "LIGHT",
            ),
        )
        db.weekTargets().upsert(WeeklyWalkTargetEntity(week, target))
        if (weightKg != null) {
            db.weights().insert(
                WeightEntryEntity(
                    localDate = Dates.iso(today),
                    recordedAtEpochMs = now.toEpochMilli(),
                    weightKg = weightKg,
                ),
            )
        }
    }

    suspend fun setUnits(units: String) = mutate { settings ->
        settings.copy(units = units)
    }

    suspend fun setHeight(cm: Double?) = mutate { it.copy(heightCm = cm) }

    suspend fun setGoal(kg: Double?) = mutate { it.copy(goalWeightKg = kg) }

    suspend fun setAutoStepUp(enabled: Boolean) = mutate { it.copy(autoStepUp = enabled) }

    suspend fun setWalkTarget(
        minutes: Int,
        today: LocalDate = deviceToday(),
    ) = locked {
        val settings = ensureSettings()
        val target = minutes.coerceIn(1, 600)
        db.settings().upsert(settings.copy(weeklyWalkTargetMin = target))
        val week = Dates.iso(Dates.weekStart(today))
        db.weekTargets().upsert(WeeklyWalkTargetEntity(week, target))
    }

    suspend fun logWeight(
        localDate: String,
        weightKg: Double,
        recordedAt: Instant = clock(),
    ) = locked {
        db.weights().insert(
            WeightEntryEntity(
                localDate = localDate,
                recordedAtEpochMs = recordedAt.toEpochMilli(),
                weightKg = weightKg,
            ),
        )
    }

    suspend fun toggleFast(
        today: LocalDate = deviceToday(),
        now: Instant = clock(),
    ) = locked {
        val iso = Dates.iso(today)
        val current = db.dailies().get(iso) ?: DailyRecordEntity(localDate = iso)
        db.dailies().upsert(current.copy(fasted = !current.fasted))
    }

    suspend fun markTrainDone(
        today: LocalDate = deviceToday(),
        now: Instant = clock(),
    ) = locked {
        val iso = Dates.iso(today)
        val current = db.dailies().get(iso) ?: DailyRecordEntity(localDate = iso)
        db.dailies().upsert(
            current.copy(
                trainDone = true,
                trainCompletedAtEpochMs = now.toEpochMilli(),
            ),
        )
    }

    suspend fun addWalk(
        minutes: Int,
        today: LocalDate = deviceToday(),
        now: Instant = clock(),
    ) = locked {
        ensureCurrentWeekLocked(today)
        db.walks().insert(
            WalkSessionEntity(
                localDate = Dates.iso(today),
                recordedAtEpochMs = now.toEpochMilli(),
                minutes = minutes.coerceIn(1, 300),
            ),
        )
    }

    /**
     * Example history for screenshots. Not called on a normal launch.
     * Numbers follow the Layout 1 mockups where the rules allow it.
     */
    suspend fun seedExample(today: LocalDate = deviceToday()) = locked {
        val settings = ensureSettings()
        db.weights().clear()
        db.walks().clear()
        db.dailies().clear()
        db.weekTargets().clear()
        val week = Dates.weekStart(today)
        val anchor = week.minusWeeks(2)
        db.settings().upsert(
            settings.copy(
                heightCm = 172.0,
                goalWeightKg = 68.0,
                units = "METRIC",
                theme = "LIGHT",
                weeklyWalkTargetMin = 90,
                walkSessionDefaultMin = 30,
                autoStepUp = true,
                setupComplete = true,
                planAnchorWeek = Dates.iso(anchor),
                v1LegacyDataCleared = true,
            ),
        )
        val story = listOf(
            56 to 76.0,
            42 to 75.2,
            28 to 74.4,
            21 to 74.0,
            11 to 73.8,
            6 to 73.1,
            3 to 72.9,
            0 to 72.4,
        )
        story.forEach { (daysAgo, kg) ->
            val date = today.minusDays(daysAgo.toLong())
            db.weights().insert(
                WeightEntryEntity(
                    localDate = Dates.iso(date),
                    recordedAtEpochMs = date.atTime(6, 40).atZone(zone).toInstant().toEpochMilli(),
                    weightKg = kg,
                ),
            )
        }
        for (ago in 0..4) {
            val date = Dates.iso(today.minusDays(ago.toLong()))
            val existing = db.dailies().get(date) ?: DailyRecordEntity(localDate = date)
            db.dailies().upsert(existing.copy(fasted = true))
        }
        val trainDay = Dates.iso(today.minusDays(3))
        val train = db.dailies().get(trainDay) ?: DailyRecordEntity(localDate = trainDay)
        db.dailies().upsert(train.copy(trainDone = true, trainCompletedAtEpochMs = 1L))

        val previous = week.minusWeeks(1)
        val before = week.minusWeeks(2)
        db.weekTargets().upsert(WeeklyWalkTargetEntity(Dates.iso(before), 90))
        db.weekTargets().upsert(WeeklyWalkTargetEntity(Dates.iso(previous), 90))
        db.weekTargets().upsert(WeeklyWalkTargetEntity(Dates.iso(week), 90))
        db.walks().insert(
            WalkSessionEntity(
                localDate = Dates.iso(before.plusDays(1)),
                recordedAtEpochMs = 1,
                minutes = 20,
            ),
        )
        listOf(0, 2, 4).forEach { offset ->
            db.walks().insert(
                WalkSessionEntity(
                    localDate = Dates.iso(previous.plusDays(offset.toLong())),
                    recordedAtEpochMs = 2,
                    minutes = 30,
                ),
            )
        }
        db.walks().insert(
            WalkSessionEntity(
                localDate = Dates.iso(week),
                recordedAtEpochMs = 3,
                minutes = 40,
            ),
        )
    }

    suspend fun ensureCurrentWeek(today: LocalDate = deviceToday()) = gate.withLock {
        ensureSettings()
        ensureCurrentWeekLocked(today)
    }

    private suspend fun mutate(
        block: (SettingsEntity) -> SettingsEntity,
    ) = locked {
        val settings = ensureSettings()
        db.settings().upsert(block(settings).copy(theme = "LIGHT"))
    }

    private suspend fun ensureSettings(): SettingsEntity {
        val existing = db.settings().get()
        if (existing != null) return existing
        val created = SettingsEntity()
        db.settings().upsert(created)
        return created
    }

    private suspend fun clearLegacyOnce() {
        val settings = ensureSettings()
        if (settings.v1LegacyDataCleared) return
        LegacyDataCleaner.clear(context)
        db.settings().upsert(settings.copy(v1LegacyDataCleared = true))
    }

    private suspend fun syncPlan() {
        val seed = PlanSeedLoader.load(context)
        sessions.value = seed.sessions
        val existing = db.plan().all().associateBy { it.id }
        val seedIds = seed.items.map { it.id }.toSet()
        val toWrite = seed.items.mapNotNull { item ->
            val row = existing[item.id]
            when {
                row == null -> item
                row.userModified -> null
                else -> item.copy(userModified = false, seedVersion = seed.seedVersion)
            }
        }
        if (toWrite.isNotEmpty()) db.plan().upsertAll(toWrite)
        existing.values.forEach { row ->
            if (row.id !in seedIds && !row.userModified) db.plan().delete(row.id)
        }
    }

    private suspend fun ensureCurrentWeekLocked(today: LocalDate) {
        val settings = ensureSettings()
        val week = Dates.iso(Dates.weekStart(today))
        if (db.weekTargets().get(week) != null) return
        val history = completedWeeksBefore(week)
        val next = WalkRamp.nextTarget(
            currentTarget = settings.weeklyWalkTargetMin,
            autoStepUp = settings.autoStepUp,
            completedOldestFirst = history,
        )
        if (next != settings.weeklyWalkTargetMin) {
            db.settings().upsert(settings.copy(weeklyWalkTargetMin = next))
        }
        db.weekTargets().upsert(WeeklyWalkTargetEntity(week, next))
    }

    private suspend fun completedWeeksBefore(weekStart: String): List<WalkRamp.CompletedWeek> {
        return db.weekTargets().all()
            .filter { it.weekStart < weekStart }
            .map { row ->
                val end = Dates.iso(Dates.parse(row.weekStart).plusDays(7))
                WalkRamp.CompletedWeek(
                    weekStart = row.weekStart,
                    targetMin = row.targetMin,
                    minutes = db.walks().minutesBetween(row.weekStart, end),
                )
            }
    }
}
