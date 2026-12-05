package com.rafi.movementplan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rafi.movementplan.data.db.AppDatabase
import com.rafi.movementplan.data.repo.MovementRepository
import com.rafi.movementplan.widget.TodaySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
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
class TodayFlowTest {
    @Test
    fun twoWritesInARowBothShowOnTheSameCollection() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val today = LocalDate.parse("2026-12-01")
        val repo = MovementRepository(
            context,
            db,
            widgetRefresh = {},
            zone = ZoneId.of("UTC"),
            clock = { Instant.parse("2026-12-01T09:00:00Z") },
        )
        repo.prepare(today)

        val seen = Channel<TodaySnapshot>(capacity = Channel.UNLIMITED)
        val job = launch(Dispatchers.Default) {
            repo.observeToday(today).collect { seen.send(it) }
        }
        val first = awaitSnapshot(seen) { !it.fastDone && !it.trainDone }
        assertFalse(first.logDone)

        repo.toggleFast(today)
        val afterFast = awaitSnapshot(seen) { it.fastDone && !it.trainDone }
        assertFalse(afterFast.trainDone)

        repo.markTrainDone(today)
        val afterTrain = awaitSnapshot(seen) { it.fastDone && it.trainDone }
        assertTrue(afterTrain.fastDone)
        assertTrue(afterTrain.trainDone)

        job.cancel()
        db.close()
    }

    private suspend fun awaitSnapshot(
        seen: Channel<TodaySnapshot>,
        match: (TodaySnapshot) -> Boolean,
    ): TodaySnapshot {
        while (true) {
            val next = withTimeout(5_000) { seen.receive() }
            if (match(next)) return next
        }
    }
}
