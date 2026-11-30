package com.rafi.movementplan

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import com.rafi.movementplan.app.AppContainer
import androidx.glance.appwidget.updateAll
import com.rafi.movementplan.widget.MidnightAlarm
import com.rafi.movementplan.widget.TodayWidget
import kotlinx.coroutines.launch

class MovementPlanApp : Application() {
    lateinit var container: AppContainer
        private set

    private val clockChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // TIME_SET and DATE_CHANGED are not delivered to a manifest receiver.
            MidnightAlarm.schedule(context)
            val pending = goAsync()
            container.scope.launch {
                try {
                    container.repository.prepare()
                    TodayWidget().updateAll(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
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
        registerComponentCallbacks(object : android.content.ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                container.scope.launch {
                    runCatching { TodayWidget().updateAll(this@MovementPlanApp) }
                }
            }

            override fun onLowMemory() = Unit
        })
        MidnightAlarm.schedule(this)
        container.scope.launch {
            container.repository.prepare()
            runCatching { TodayWidget().updateAll(this@MovementPlanApp) }
        }
    }
}
