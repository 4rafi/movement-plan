package com.rafi.movementplan

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

class TodayWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        MidnightAlarm.schedule(context)
        val views = TodayWidgetRenderer.views(context, WidgetStateStore.load(context))
        manager.updateAppWidget(ids, views)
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
            -> {
                MidnightAlarm.schedule(context)
                TodayWidgetRenderer.refresh(context)
            }
        }
    }
}
