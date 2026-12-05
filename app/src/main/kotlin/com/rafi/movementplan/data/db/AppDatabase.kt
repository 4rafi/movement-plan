package com.rafi.movementplan.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SettingsEntity::class,
        DailyRecordEntity::class,
        WeightEntryEntity::class,
        WalkSessionEntity::class,
        WeeklyWalkTargetEntity::class,
        PlanItemEntity::class,
    ],
    version = 2,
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
                .addMigrations(MIGRATION_1_2)
                .build()

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE settings ADD COLUMN lastBackupEpochMs INTEGER")
            }
        }
    }
}
