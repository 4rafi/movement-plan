package com.rafi.movementplan

import android.content.Context
import android.webkit.JavascriptInterface

/**
 * Page entry point: `MovementPlan.updateToday(json)`.
 *
 * JSON fields: date (yyyy-MM-dd), weekStart (Monday, yyyy-MM-dd), logDone, fastDone,
 * trainDone, walkMin, walkTargetMin.
 * The page calls this on load and whenever any of those values change.
 */
class WidgetBridge(private val appContext: Context) {
    @JavascriptInterface
    fun updateToday(json: String?) {
        if (json.isNullOrBlank()) return
        try {
            val snapshot = WidgetStateStore.save(appContext, json) ?: return
            TodayWidgetRenderer.refresh(appContext, snapshot.forToday(localToday(), localWeekStart()))
            MidnightAlarm.schedule(appContext)
        } catch (ignored: Exception) {
            // A bad payload or a too-large widget update must not crash the WebView thread.
        }
    }
}
