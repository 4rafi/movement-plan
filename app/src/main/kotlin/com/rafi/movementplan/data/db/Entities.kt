package com.rafi.movementplan.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val heightCm: Double? = null,
    val goalWeightKg: Double? = null,
    val units: String = "METRIC",
    val theme: String = "LIGHT",
    val weeklyWalkTargetMin: Int = 90,
    val walkSessionDefaultMin: Int = 30,
    val autoStepUp: Boolean = true,
    val setupComplete: Boolean = false,
    val planAnchorWeek: String? = null,
    val v1LegacyDataCleared: Boolean = false,
    /** Epoch millis of the last successful file backup. Null until the first one. */
    val lastBackupEpochMs: Long? = null,
)

@Entity(tableName = "daily_records")
data class DailyRecordEntity(
    @PrimaryKey val localDate: String,
    val fasted: Boolean = false,
    val trainDone: Boolean = false,
    val trainCompletedAtEpochMs: Long? = null,
)

@Entity(
    tableName = "weight_entries",
    indices = [Index("localDate"), Index("recordedAtEpochMs")],
)
data class WeightEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localDate: String,
    val recordedAtEpochMs: Long,
    val weightKg: Double,
    val source: String = SOURCE_MANUAL,
)

@Entity(
    tableName = "walk_sessions",
    indices = [Index("localDate")],
)
data class WalkSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localDate: String,
    val recordedAtEpochMs: Long,
    val minutes: Int,
    val source: String = SOURCE_MANUAL,
)

@Entity(tableName = "weekly_walk_targets")
data class WeeklyWalkTargetEntity(
    @PrimaryKey val weekStart: String,
    val targetMin: Int,
)

@Entity(tableName = "plan_items")
data class PlanItemEntity(
    @PrimaryKey val id: String,
    val category: String,
    val sortOrder: Int,
    val title: String,
    val body: String,
    val exerciseId: String? = null,
    val reps: String? = null,
    val tempo: String? = null,
    val holdSec: Int? = null,
    val enabled: Boolean = true,
    val seedVersion: Int = 1,
    val userModified: Boolean = false,
)

const val SOURCE_MANUAL = "MANUAL"
const val SOURCE_HEALTH_CONNECT = "HEALTH_CONNECT"
