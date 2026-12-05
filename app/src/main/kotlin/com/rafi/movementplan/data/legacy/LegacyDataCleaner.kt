package com.rafi.movementplan.data.legacy

import android.content.Context
import java.io.File

/**
 * One-shot wipe of leftover v1 WebView files and the widget snapshot.
 * Deletes the files directly. It does not start WebView, and it does not read the data.
 */
object LegacyDataCleaner {
    const val WIDGET_PREFS = "movement_plan_widget"

    fun clear(context: Context) {
        val root = context.dataDir
        root.listFiles()?.forEach { child ->
            if (child.name.contains("webview", ignoreCase = true)) {
                child.deleteRecursively()
            }
        }
        listOf(
            "app_webview",
            "app_webview_cache",
            "cache/WebView",
            "shared_prefs/$WIDGET_PREFS.xml",
            "shared_prefs/WebViewChromiumPrefs.xml",
            "databases/webview.db",
            "databases/webviewCache.db",
        ).forEach { relative ->
            File(root, relative).deleteRecursively()
        }
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name.contains("webview", ignoreCase = true)) {
                child.deleteRecursively()
            }
        }
        context.codeCacheDir.listFiles()?.forEach { child ->
            if (child.name.contains("webview", ignoreCase = true)) {
                child.deleteRecursively()
            }
        }
    }
}
