package com.rafi.movementplan.data.legacy

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.io.File

/**
 * One-shot wipe of the v1 WebView store and widget snapshot.
 * The values are not read. v2 starts empty on purpose.
 */
object LegacyDataCleaner {
    const val WIDGET_PREFS = "movement_plan_widget"

    fun clear(context: Context) {
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val root = context.dataDir
        listOf("app_webview", "app_webview_cache").forEach { name ->
            runCatching { File(root, name).deleteRecursively() }
        }
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name.contains("webview", ignoreCase = true)) {
                runCatching { child.deleteRecursively() }
            }
        }
    }
}
