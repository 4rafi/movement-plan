package com.rafi.movementplan.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.domain.units.Units
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomBaselineTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun emptyDatabaseAndFixtureOpenAtVersion1() {
        helper.createDatabase(EMPTY, 1).close()
        helper.runMigrationsAndValidate(EMPTY, 1, true).close()

        val fixture = helper.createDatabase(FIXTURE, 1)
        fixture.execSQL(
            "INSERT INTO settings (id, units, theme, weeklyWalkTargetMin, walkSessionDefaultMin, autoStepUp, setupComplete, v1LegacyDataCleared) " +
                "VALUES (1, 'METRIC', 'LIGHT', 90, 30, 1, 1, 1)",
        )
        fixture.execSQL(
            "INSERT INTO weight_entries (localDate, recordedAtEpochMs, weightKg, source) VALUES ('2026-11-30', 1, 72.4, 'MANUAL')",
        )
        fixture.close()
        val opened = helper.runMigrationsAndValidate(FIXTURE, 1, true)
        val cursor = opened.query("SELECT weightKg FROM weight_entries")
        assertTrue(cursor.moveToFirst())
        assertEquals(72.4, cursor.getDouble(0), 0.0)
        cursor.close()
        opened.close()
    }

    @Test
    fun rampFreezesPastWeeksAndAUnitSwitchKeepsKilograms() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val zone = ZoneId.of("Asia/Jakarta")
        val now = AtomicReference(instant(zone, "2026-11-16"))
        val repo = MovementRepository(context, db, widgetRefresh = {}, zone = zone, clock = { now.get() })
        fun on(iso: String) { now.set(instant(zone, iso)) }
        val first = LocalDate.parse("2026-11-16")
        on("2026-11-16")
        repo.prepare(first)
        on("2026-11-17")
        repo.addWalk(90, first.plusDays(1))
        val second = LocalDate.parse("2026-11-23")
        on("2026-11-23")
        repo.prepare(second)
        repo.addWalk(90, second)
        val third = LocalDate.parse("2026-11-30")
        on("2026-11-30")
        repo.prepare(third)
        val settings = db.settings().get()
        assertEquals(105, settings?.weeklyWalkTargetMin)
        assertEquals(90, db.weekTargets().get("2026-11-16")?.targetMin)
        assertEquals(90, db.weekTargets().get("2026-11-23")?.targetMin)
        assertEquals(105, db.weekTargets().get("2026-11-30")?.targetMin)

        repo.setWalkTarget(80, third)
        assertEquals(80, db.settings().get()?.weeklyWalkTargetMin)
        assertEquals(80, db.weekTargets().get("2026-11-30")?.targetMin)
        assertEquals(90, db.weekTargets().get("2026-11-16")?.targetMin)
        assertEquals(90, db.weekTargets().get("2026-11-23")?.targetMin)

        on("2026-11-30")
        repo.addWalk(80, third)
        on("2026-12-07")
        repo.prepare(LocalDate.parse("2026-12-07"))
        assertEquals(80, db.settings().get()?.weeklyWalkTargetMin)
        repo.addWalk(80, LocalDate.parse("2026-12-07"))
        on("2026-12-14")
        repo.prepare(LocalDate.parse("2026-12-14"))
        assertEquals(95, db.settings().get()?.weeklyWalkTargetMin)
        assertEquals(80, db.weekTargets().get("2026-11-30")?.targetMin)
        assertEquals(80, db.weekTargets().get("2026-12-07")?.targetMin)
        assertEquals(95, db.weekTargets().get("2026-12-14")?.targetMin)

        repo.logWeight("2026-12-14", 72.4)
        repo.setUnits(Units.IMPERIAL)
        assertEquals(72.4, db.weights().all().last().weightKg, 0.0)
        assertEquals(Units.IMPERIAL, db.settings().get()?.units)
        assertTrue(db.settings().get()?.v1LegacyDataCleared == true)
        assertNotNull(db.plan().all().firstOrNull { it.title == "Pelvic tilt" })
        assertEquals(1, db.plan().all().first { it.id == "core-pelvic-tilt" }.seedVersion)
        assertEquals(false, db.plan().all().first { it.id == "core-pelvic-tilt" }.userModified)
        val anchor = db.settings().get()?.planAnchorWeek
        assertNull(anchor)
        db.close()
    }

    @Test
    fun migrationFromVersion1KeepsExistingRows() {
        val created = helper.createDatabase(UPGRADE, 1)
        created.execSQL(
            "INSERT INTO settings (id, units, theme, weeklyWalkTargetMin, walkSessionDefaultMin, autoStepUp, setupComplete, v1LegacyDataCleared) " +
                "VALUES (1, 'METRIC', 'LIGHT', 90, 30, 1, 1, 1)",
        )
        created.execSQL(
            "INSERT INTO weight_entries (localDate, recordedAtEpochMs, weightKg, source) VALUES ('2026-12-01', 1, 72.4, 'MANUAL')",
        )
        created.close()
        val upgraded = helper.runMigrationsAndValidate(UPGRADE, 2, true, AppDatabase.MIGRATION_1_2)
        val weight = upgraded.query("SELECT weightKg FROM weight_entries")
        assertTrue(weight.moveToFirst())
        assertEquals(72.4, weight.getDouble(0), 0.0)
        weight.close()
        val settings = upgraded.query("SELECT weeklyWalkTargetMin, lastBackupEpochMs FROM settings")
        assertTrue(settings.moveToFirst())
        assertEquals(90, settings.getInt(0))
        assertTrue(settings.isNull(1))
        settings.close()
        upgraded.close()
    }

    companion object {
        private const val UPGRADE = "upgrade-v1"
        private const val EMPTY = "empty-v1"
        private const val FIXTURE = "fixture-v1"

        private fun instant(zone: ZoneId, iso: String): Instant =
            LocalDate.parse(iso).atTime(10, 0).atZone(zone).toInstant()
    }
}
