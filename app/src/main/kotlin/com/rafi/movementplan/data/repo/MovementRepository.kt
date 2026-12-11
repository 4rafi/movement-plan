package com.rafi.movementplan.data.repo

import android.content.Context
import android.net.Uri
import androidx.annotation.VisibleForTesting
import com.rafi.movementplan.data.backup.BackupCodec
import com.rafi.movementplan.data.backup.BackupDocument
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    /**
     * Live rings for [today]. Each Room write emits again on the same
     * collection, so an open widget session can redraw without another query.
     */
    fun observeToday(today: LocalDate = deviceToday()): Flow<TodaySnapshot> = combine(
        combine(
            db.settings().observe(),
            db.dailies().observe(),
            db.weights().observe(),
        ) { settings, dailies, weights -> Triple(settings, dailies, weights) },
        combine(
            db.walks().observe(),
            db.weekTargets().observe(),
        ) { walks, targets -> walks to targets },
    ) { first, second ->
        assembleToday(today, first.first, first.second, first.third, second.first, second.second)
    }.distinctUntilChanged()

    suspend fun todaySnapshot(today: LocalDate = deviceToday()): TodaySnapshot {
        ensureCurrentWeek(today)
        return assembleToday(
            today,
            db.settings().get(),
            db.dailies().all(),
            db.weights().all(),
            db.walks().all(),
            db.weekTargets().all(),
        )
    }

    private fun assembleToday(
        today: LocalDate,
        settings: SettingsEntity?,
        dailies: List<DailyRecordEntity>,
        weights: List<WeightEntryEntity>,
        walks: List<WalkSessionEntity>,
        targets: List<WeeklyWalkTargetEntity>,
    ): TodaySnapshot {
        val iso = Dates.iso(today)
        val week = Dates.iso(Dates.weekStart(today))
        val end = Dates.iso(Dates.parse(week).plusDays(7))
        val daily = dailies.find { it.localDate == iso }
        val minutes = walks
            .filter { it.localDate >= week && it.localDate < end }
            .sumOf { it.minutes }
        val target = targets.find { it.weekStart == week }?.targetMin
            ?: settings?.weeklyWalkTargetMin
            ?: TodaySnapshot.DEFAULT_TARGET_MIN
        return TodaySnapshot(
            date = iso,
            weekStart = week,
            logDone = weights.any { it.localDate == iso },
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

    suspend fun backupDocument(now: Instant = clock()): BackupDocument {
        ensureSettings()
        return BackupDocument(
            exportedAt = OffsetDateTime.ofInstant(now, zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            settings = db.settings().get() ?: SettingsEntity(),
            dailyRecords = db.dailies().all(),
            weightEntries = db.weights().all(),
            walkSessions = db.walks().all(),
            planItems = db.plan().all(),
            weeklyWalkTargets = db.weekTargets().all(),
        )
    }

    /** Writes a validated backup, then records the time only after the file is stored. */
    suspend fun exportTo(uri: Uri, now: Instant = clock()) {
        val json = BackupCodec.encode(backupDocument(now))
        BackupCodec.decode(json)
        val stream = context.contentResolver.openOutputStream(uri, BackupCodec.WRITE_MODE)
            ?: throw IOException("Could not open the backup file")
        stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        recordBackup(now)
    }

    fun readBackup(uri: Uri): BackupDocument {
        val text = try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open the backup file")
            stream.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (error: Exception) {
            throw IOException("Could not read the backup file", error)
        }
        return BackupCodec.decode(text)
    }

    /** Replaces the database under the write lock, then refreshes the widget. */
    suspend fun restore(document: BackupDocument) = locked {
        BackupCodec.decode(BackupCodec.encode(document))
        db.withTransaction {
            db.weights().clear()
            db.walks().clear()
            db.dailies().clear()
            db.weekTargets().clear()
            db.plan().clear()
            db.settings().upsert(document.settings.copy(id = 1))
            document.dailyRecords.forEach { db.dailies().upsert(it) }
            document.weightEntries.forEach { db.weights().insert(it.copy()) }
            document.walkSessions.forEach { db.walks().insert(it.copy()) }
            document.weeklyWalkTargets.forEach { db.weekTargets().upsert(it) }
            db.plan().upsertAll(document.planItems)
            val sqlite = db.openHelper.writableDatabase
            listOf("weight_entries", "walk_sessions").forEach { table ->
                sqlite.execSQL("DELETE FROM sqlite_sequence WHERE name = '$table'")
                sqlite.execSQL(
                    "INSERT INTO sqlite_sequence(name, seq) SELECT '$table', IFNULL(MAX(id), 0) FROM $table",
                )
            }
            restoreFault?.invoke()
        }
    }

    private suspend fun recordBackup(at: Instant) = mutate {
        it.copy(lastBackupEpochMs = at.toEpochMilli())
    }

    companion object {
        /**
         * Test hook. When set, it runs inside the restore transaction after the
         * writes so a thrown exception proves the whole restore rolls back.
         */
        @Volatile
        @VisibleForTesting
        internal var restoreFault: (() -> Unit)? = null
    }
}
