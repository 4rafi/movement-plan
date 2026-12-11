package com.rafi.movementplan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rafi.movementplan.data.backup.BackupCodec
import com.rafi.movementplan.data.backup.BackupFormatException
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.data.repo.WidgetRefresh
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

    @Test
    fun malformedDatesAreRejectedAndDoNotCrashRestore() = runBlocking {
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode(minimalBackup(weightDate = "2026-02-31"))
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode(minimalBackup(weightDate = "yesterday"))
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode(minimalBackup(week = "2026-13-01"))
        }
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode(minimalBackup(planAnchor = "not-a-date"))
        }
        val decoded = BackupCodec.decode(minimalBackup())
        assertEquals("2026-11-23", decoded.settings.planAnchorWeek)
        assertEquals("2026-12-01", decoded.dailyRecords.single().localDate)

        val db = database()
        val repo = repo(db, ZoneId.of("UTC"), Instant.parse("2026-12-01T09:00:00Z"))
        repo.prepare(LocalDate.parse("2026-12-01"))
        repo.logWeight("2026-12-01", 72.4)
        val before = db.weights().all()
        val bad = repo.backupDocument().let { document ->
            document.copy(settings = document.settings.copy(planAnchorWeek = "2026-02-31"))
        }
        assertThrows(BackupFormatException::class.java) {
            runBlocking { repo.restore(bad) }
        }
        assertEquals(before, db.weights().all())
        db.close()
    }

    @Test
    fun failedRestoreRollsBackAndSkipsTheWidgetRefresh() = runBlocking {
        var refreshes = 0
        val db = database()
        val repo = repo(
            db,
            ZoneId.of("UTC"),
            Instant.parse("2026-12-01T09:00:00Z"),
            WidgetRefresh { refreshes++ },
        )
        repo.prepare(LocalDate.parse("2026-12-01"))
        repo.logWeight("2026-12-01", 72.4)
        val beforeWeights = db.weights().all()
        val beforeSettings = db.settings().get()
        val beforeRefresh = refreshes
        val document = repo.backupDocument().let { snapshot ->
            snapshot.copy(
                weightEntries = snapshot.weightEntries.map { it.copy(weightKg = 50.0) },
            )
        }
        MovementRepository.restoreFault = { error("injected failure") }
        try {
            assertThrows(IllegalStateException::class.java) {
                runBlocking { repo.restore(document) }
            }
        } finally {
            MovementRepository.restoreFault = null
        }
        assertEquals(beforeWeights, db.weights().all())
        assertEquals(beforeSettings, db.settings().get())
        assertEquals(beforeRefresh, refreshes)
        assertTrue(db.weights().all().none { it.weightKg == 50.0 })
        db.close()
    }

    @Test
    fun aSuccessfulRestoreRefreshesTheWidgetImmediately() = runBlocking {
        var refreshes = 0
        val db = database()
        val repo = repo(
            db,
            ZoneId.of("UTC"),
            Instant.parse("2026-12-01T09:00:00Z"),
            WidgetRefresh { refreshes++ },
        )
        repo.prepare(LocalDate.parse("2026-12-01"))
        val before = refreshes
        repo.restore(repo.backupDocument())
        assertTrue(refreshes > before)
        db.close()
    }

    @Test
    fun readFailuresAreNotReportedAsABadBackup() {
        val db = database()
        val repo = repo(db, ZoneId.of("UTC"), Instant.parse("2026-12-01T09:00:00Z"))
        assertThrows(java.io.IOException::class.java) {
            repo.readBackup(android.net.Uri.parse("content://com.rafi.movementplan.missing/backup.json"))
        }
        assertEquals(
            "That file isn't a Movement Plan backup.",
            BackupCodec.readNotice(BackupFormatException("bad")),
        )
        assertEquals("Couldn't read the backup.", BackupCodec.readNotice(java.io.IOException("io")))
        assertEquals("Couldn't restore the backup.", BackupCodec.restoreNotice(java.io.IOException("io")))
        assertEquals("wt", BackupCodec.WRITE_MODE)
        db.close()
    }

    private fun minimalBackup(
        planAnchor: String? = "2026-11-23",
        weightDate: String = "2026-12-01",
        week: String = "2026-11-23",
    ): String {
        val anchor = if (planAnchor == null) "null" else "\"$planAnchor\""
        return """
            {
              "format":"movement-plan-backup",
              "version":1,
              "exportedAt":"2026-12-01T16:50:00Z",
              "settings":{"planAnchorWeek":$anchor,"heightCm":172},
              "dailyRecords":[{"localDate":"$weightDate","fasted":false,"trainDone":false}],
              "weightEntries":[],
              "walkSessions":[],
              "planItems":[],
              "weeklyWalkTargets":[{"weekStart":"$week","targetMin":90}]
            }
        """.trimIndent()
    }

    private fun database(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun repo(
        db: AppDatabase,
        zone: ZoneId,
        clock: Instant,
        refresh: WidgetRefresh = WidgetRefresh { },
    ) = MovementRepository(
        ApplicationProvider.getApplicationContext(),
        db,
        widgetRefresh = refresh,
        zone = zone,
        clock = { clock },
    )
}
