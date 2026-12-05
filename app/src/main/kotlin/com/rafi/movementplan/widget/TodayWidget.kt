package com.rafi.movementplan.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.rafi.movementplan.MovementPlanApp
import com.rafi.movementplan.data.repo.WidgetRefresh
import com.rafi.movementplan.domain.date.Dates
import kotlinx.coroutines.flow.first

/**
 * Glance shell around the v1 card. The RemoteViews carry both light and dark
 * colours, so the launcher can swap modes without another process round trip.
 *
 * Glance 1.2 [updateAll] only writes the session's Glance state. This content
 * does not use that state as its data. It collects a Room [kotlinx.coroutines.flow.Flow]
 * of [TodaySnapshot], so a second log while the session is open emits again
 * and the rings redraw.
 */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = (context.applicationContext as MovementPlanApp).container.repository
        val today = repository.observeToday()
        val initial = runCatching { today.first() }.getOrElse { error ->
            Log.e(TAG, "Could not read today's record", error)
            TodaySnapshot.empty("", "")
        }
        provideContent {
            val size = LocalSize.current
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.value.toInt())
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.height.value.toInt())
            }
            val snapshot by today.collectAsState(initial)
            val shown = snapshot.forToday(
                Dates.iso(Dates.today()),
                Dates.iso(Dates.weekStart(Dates.today())),
            )
            Box(modifier = GlanceModifier.fillMaxSize()) {
                AndroidRemoteViews(
                    remoteViews = TodayWidgetRenderer.views(context, shown, options),
                    modifier = GlanceModifier.fillMaxSize(),
                )
            }
        }
    }

    private companion object {
        const val TAG = "TodayWidget"
    }
}

class GlanceWidgetRefresh(private val context: Context) : WidgetRefresh {
    override suspend fun onSnapshot(snapshot: TodaySnapshot) {
        runCatching { TodayWidget().updateAll(context) }
            .onFailure { Log.e("TodayWidget", "Glance update failed", it) }
    }
}
