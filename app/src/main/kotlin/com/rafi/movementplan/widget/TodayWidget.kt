package com.rafi.movementplan.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.updateAll
import com.rafi.movementplan.MovementPlanApp
import com.rafi.movementplan.data.repo.WidgetRefresh
import kotlinx.coroutines.launch

/**
 * Glance shell around the v1 card. The RemoteViews carry both light and dark
 * colours, so the launcher can swap modes without another process round trip.
 */
class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = load(context)
        provideContent {
            AndroidRemoteViews(
                remoteViews = TodayWidgetRenderer.views(context, snapshot, null),
                modifier = GlanceModifier,
            )
        }
    }

    companion object {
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

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MidnightAlarm.schedule(context)
    }

    override fun onDisabled(context: Context) {
        MidnightAlarm.cancel(context)
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in REFRESH_ACTIONS) {
            MidnightAlarm.schedule(context)
            val pending = goAsync()
            val app = context.applicationContext as MovementPlanApp
            app.container.scope.launch {
                try {
                    app.container.repository.prepare()
                    glanceAppWidget.updateAll(context)
                } catch (failure: Exception) {
                    Log.e(TAG, "Widget refresh failed", failure)
                } finally {
                    pending.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        private const val TAG = "TodayWidget"
        private val REFRESH_ACTIONS = setOf(
            MidnightAlarm.ACTION,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
        )
    }
}

class GlanceWidgetRefresh(private val context: Context) : WidgetRefresh {
    override suspend fun onSnapshot(snapshot: TodaySnapshot) {
        runCatching { TodayWidget().updateAll(context) }
            .onFailure { Log.e("TodayWidget", "Glance update failed", it) }
    }
}
