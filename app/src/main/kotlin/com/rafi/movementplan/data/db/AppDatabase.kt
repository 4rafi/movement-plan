package com.rafi.movementplan.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SettingsEntity::class,
        DailyRecordEntity::class,
        WeightEntryEntity::class,
        WalkSessionEntity::class,
        WeeklyWalkTargetEntity::class,
        PlanItemEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun settings(): SettingsDao
    abstract fun dailies(): DailyDao
    abstract fun weights(): WeightDao
    abstract fun walks(): WalkDao
    abstract fun weekTargets(): WeekTargetDao
    abstract fun plan(): PlanDao

    companion object {
        const val NAME = "movement-plan.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .build()
    }
}
