package com.rafi.movementplan

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class TodayWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        MidnightAlarm.schedule(context)
        val state = WidgetStateStore.load(context)
        for (id in ids) {
            manager.updateAppWidget(
                id,
                TodayWidgetRenderer.views(context, state, manager.getAppWidgetOptions(id)),
            )
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle,
    ) {
        MidnightAlarm.schedule(context)
        manager.updateAppWidget(
            id,
            TodayWidgetRenderer.views(context, WidgetStateStore.load(context), newOptions),
        )
    }

    override fun onEnabled(context: Context) {
        MidnightAlarm.schedule(context)
    }

    override fun onDisabled(context: Context) {
        MidnightAlarm.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            MidnightAlarm.ACTION,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                MidnightAlarm.schedule(context)
                TodayWidgetRenderer.refresh(context)
            }
        }
    }
}
