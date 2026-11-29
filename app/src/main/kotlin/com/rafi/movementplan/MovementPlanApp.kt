package com.rafi.movementplan

import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration

class MovementPlanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                // Redraw ring bitmaps when light and dark swap while this process is alive.
                TodayWidgetRenderer.refresh(this@MovementPlanApp)
            }

            override fun onLowMemory() = Unit
        })
    }
}
