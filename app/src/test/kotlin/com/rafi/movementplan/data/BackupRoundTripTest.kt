package com.rafi.movementplan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rafi.movementplan.data.backup.BackupCodec
import com.rafi.movementplan.data.backup.BackupFormatException
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.repo.MovementRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRoundTripTest {
    @Test
    fun exportThenImportOnAFreshDatabaseMatches() = runBlocking {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.parse("2026-12-01")
        val clock = Instant.parse("2026-12-01T16:50:00Z")
        val original = database()
        val source = repo(original, zone, clock)
        source.prepare(today)
        source.completeSetup(172.0, 72.4, 90, "METRIC", today, clock)
        source.toggleFast(today, clock)
        source.addWalk(40, today, clock)
        val document = source.backupDocument(clock)
        val decoded = BackupCodec.decode(BackupCodec.encode(document))
        assertEquals("movement-plan-backup", BackupCodec.FORMAT)
        assertEquals(1, decoded.version)
        assertTrue(decoded.exportedAt.contains("+") || decoded.exportedAt.endsWith("Z"))
        assertTrue(decoded.entryCount >= 3)

        val freshDb = database()
        val fresh = repo(freshDb, zone, clock)
        fresh.restore(decoded)
        assertEquals(decoded.settings.copy(id = 1), freshDb.settings().get())
        assertEquals(
            decoded.dailyRecords.sortedBy { it.localDate },
            freshDb.dailies().all().sortedBy { it.localDate },
        )
        assertEquals(decoded.weightEntries, freshDb.weights().all())
        assertEquals(decoded.walkSessions, freshDb.walks().all())
        assertEquals(decoded.weeklyWalkTargets.sortedBy { it.weekStart }, freshDb.weekTargets().all())
        assertEquals(decoded.planItems.sortedBy { it.id }, freshDb.plan().all().sortedBy { it.id })
        original.close()
        freshDb.close()
    }

    @Test
    fun aBadFileIsRejectedBeforeAnythingIsWritten() = runBlocking {
        val db = database()
        val repo = repo(db, ZoneId.of("UTC"), Instant.parse("2026-12-01T09:00:00Z"))
        repo.prepare(LocalDate.parse("2026-12-01"))
        repo.logWeight("2026-12-01", 72.4)
        val before = db.weights().all()
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode("""{"format":"other","version":1}""")
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode("""{"format":"movement-plan-backup","version":99,"exportedAt":"2026-12-01T16:50:00Z"}""")
        }
        assertEquals(before, db.weights().all())
        db.close()
    }

    private fun database(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun repo(db: AppDatabase, zone: ZoneId, clock: Instant) = MovementRepository(
        ApplicationProvider.getApplicationContext(),
        db,
        widgetRefresh = {},
        zone = zone,
        clock = { clock },
    )
}
