package com.rafi.movementplan

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import androidx.core.content.ContextCompat

class MovementPlanApp : Application() {
    private val clockChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // TIME_SET and DATE_CHANGED are not delivered to a manifest receiver on API 26+.
            // CONFIGURATION_CHANGED redraws the widget when light and dark swap.
            MidnightAlarm.schedule(context)
            TodayWidgetRenderer.refresh(context)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            clockChangeReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                // Redraw ring bitmaps when light and dark swap while this process is alive.
                TodayWidgetRenderer.refresh(this@MovementPlanApp)
            }

            override fun onLowMemory() = Unit
        })
    }
}
