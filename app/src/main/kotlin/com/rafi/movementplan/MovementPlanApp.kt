package com.rafi.movementplan

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.util.Log
import androidx.core.content.ContextCompat
import com.rafi.movementplan.app.AppContainer
import com.rafi.movementplan.motion.MotionLibrary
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
            try {
                MidnightAlarm.schedule(context)
                val pending = goAsync()
                container.scope.launch {
                    try {
                        container.repository.prepare()
                        TodayWidget().updateAll(context)
                    } catch (failure: Exception) {
                        Log.e(TAG, "Clock change refresh failed", failure)
                    } finally {
                        pending.finish()
                    }
                }
            } catch (failure: Exception) {
                Log.e(TAG, "Clock change receiver failed", failure)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        try {
            MotionLibrary(this).ensureInstalled()
        } catch (failure: Exception) {
            Log.e(TAG, "Motion pack install failed", failure)
        }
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
        try {
            MidnightAlarm.schedule(this)
        } catch (failure: Exception) {
            Log.e(TAG, "Could not schedule the midnight refresh", failure)
        }
        container.scope.launch {
            try {
                container.repository.prepare()
                TodayWidget().updateAll(this@MovementPlanApp)
            } catch (failure: Exception) {
                Log.e(TAG, "Startup prepare failed", failure)
            }
        }
    }

    private companion object {
        const val TAG = "MovementPlan"
    }
}
