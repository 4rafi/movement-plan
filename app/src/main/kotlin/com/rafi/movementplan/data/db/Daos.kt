package com.rafi.movementplan.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SettingsEntity)
}

@Dao
interface DailyDao {
    @Query("SELECT * FROM daily_records")
    fun observe(): Flow<List<DailyRecordEntity>>

    @Query("SELECT * FROM daily_records")
    suspend fun all(): List<DailyRecordEntity>

    @Query("SELECT * FROM daily_records WHERE localDate = :date")
    suspend fun get(date: String): DailyRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyRecordEntity)

    @Query("DELETE FROM daily_records")
    suspend fun clear()
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight_entries ORDER BY recordedAtEpochMs ASC, id ASC")
    fun observe(): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entries ORDER BY recordedAtEpochMs ASC, id ASC")
    suspend fun all(): List<WeightEntryEntity>

    @Query("SELECT COUNT(*) FROM weight_entries WHERE localDate = :date")
    suspend fun countOn(date: String): Int

    @Insert
    suspend fun insert(entity: WeightEntryEntity): Long

    @Query("DELETE FROM weight_entries")
    suspend fun clear()
}

@Dao
interface WalkDao {
    @Query("SELECT * FROM walk_sessions ORDER BY recordedAtEpochMs ASC, id ASC")
    fun observe(): Flow<List<WalkSessionEntity>>

    @Query("SELECT * FROM walk_sessions")
    suspend fun all(): List<WalkSessionEntity>

    @Query(
        "SELECT COALESCE(SUM(minutes), 0) FROM walk_sessions " +
            "WHERE localDate >= :startInclusive AND localDate < :endExclusive",
    )
    suspend fun minutesBetween(startInclusive: String, endExclusive: String): Int

    @Insert
    suspend fun insert(entity: WalkSessionEntity): Long

    @Query("DELETE FROM walk_sessions")
    suspend fun clear()
}

@Dao
interface WeekTargetDao {
    @Query("SELECT * FROM weekly_walk_targets ORDER BY weekStart ASC")
    fun observe(): Flow<List<WeeklyWalkTargetEntity>>

    @Query("SELECT * FROM weekly_walk_targets ORDER BY weekStart ASC")
    suspend fun all(): List<WeeklyWalkTargetEntity>

    @Query("SELECT * FROM weekly_walk_targets WHERE weekStart = :week")
    suspend fun get(week: String): WeeklyWalkTargetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WeeklyWalkTargetEntity)

    @Query("DELETE FROM weekly_walk_targets")
    suspend fun clear()
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM plan_items ORDER BY sortOrder ASC")
    fun observe(): Flow<List<PlanItemEntity>>

    @Query("SELECT * FROM plan_items")
    suspend fun all(): List<PlanItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PlanItemEntity>)

    @Query("DELETE FROM plan_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM plan_items")
    suspend fun clear()
}
