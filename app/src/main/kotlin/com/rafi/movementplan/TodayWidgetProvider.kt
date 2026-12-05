package com.rafi.movementplan

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.rafi.movementplan.widget.MidnightAlarm
import com.rafi.movementplan.widget.TodayWidget
import kotlinx.coroutines.launch

/**
 * Same fully qualified name as v1.0.6. Android matches a placed widget by class name,
 * so a rename on update removes it from the home screen.
 */
class TodayWidgetProvider : GlanceAppWidgetReceiver() {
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
            try {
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
            } catch (failure: Exception) {
                Log.e(TAG, "Widget refresh could not start", failure)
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
