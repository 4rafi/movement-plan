package com.rafi.movementplan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.rafi.movementplan.MovementPlanApp
import com.rafi.movementplan.data.repo.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Glance shell around the v1 card. The RemoteViews carry both light and dark
 * colours, so the launcher can swap modes without another process round trip.
 *
 * The snapshot is read inside [provideContent]. Glance reuses that composition
 * on [updateAll], so a value captured before the lambda would stay stale.
 */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val size = LocalSize.current
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.value.toInt())
            }
            val snapshot = loadFresh(LocalContext.current)
            AndroidRemoteViews(
                remoteViews = TodayWidgetRenderer.views(context, snapshot, options),
                modifier = GlanceModifier,
            )
        }
    }

    companion object {
        /** Reads Room on every composition, including a Glance update. */
        internal fun loadFresh(context: Context): TodaySnapshot =
            runBlocking(Dispatchers.IO) { load(context) }

        suspend fun load(context: Context): TodaySnapshot {
            val app = context.applicationContext as MovementPlanApp
            return runCatching { app.container.repository.todaySnapshot() }
                .getOrElse { error ->
                    Log.e(TAG, "Could not read today's record", error)
                    TodaySnapshot.empty("", "")
                }
        }

        private const val TAG = "TodayWidget"
    }
}

class GlanceWidgetRefresh(private val context: Context) : WidgetRefresh {
    override suspend fun onSnapshot(snapshot: TodaySnapshot) {
        runCatching { TodayWidget().updateAll(context) }
            .onFailure { Log.e("TodayWidget", "Glance update failed", it) }
    }
}
