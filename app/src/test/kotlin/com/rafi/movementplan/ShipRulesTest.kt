package com.rafi.movementplan

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.rafi.movementplan.data.legacy.LegacyDataCleaner
import com.rafi.movementplan.widget.RingBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShipRulesTest {
    @Test
    fun widgetProviderKeepsTheV1ClassName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = ComponentName(context, "com.rafi.movementplan.TodayWidgetProvider")
        val info = context.packageManager.getReceiverInfo(component, PackageManager.GET_META_DATA)
        assertTrue(info.exported)
        assertEquals(
            R.xml.today_widget_info,
            info.metaData.getInt("android.appwidget.provider"),
        )
        assertTrue(
            androidx.glance.appwidget.GlanceAppWidgetReceiver::class.java
                .isAssignableFrom(TodayWidgetProvider::class.java),
        )
    }

    @Test
    fun activityDoesNotExposeSeedOrPreviewExtras() {
        val names = MainActivity::class.java.declaredFields.map { it.name } +
            MainActivity::class.java.declaredMethods.map { it.name }
        assertFalse(names.any { it.contains("SEED") || it.contains("WIDGET_PREVIEW") || it.contains("seedExample") })
    }

    @Test
    fun legacyClearDeletesFilesAndDoesNotNeedWebView() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val web = File(context.dataDir, "app_webview").apply { mkdirs() }
        File(web, "Cookies").writeText("not-read")
        val prefs = File(context.dataDir, "shared_prefs").apply { mkdirs() }
        val widget = File(prefs, "movement_plan_widget.xml")
        widget.writeText("<map/>")
        LegacyDataCleaner.clear(context)
        assertFalse(web.exists())
        assertFalse(widget.exists())
    }

    @Test
    fun ringCapScalesStrokeAbove132px() {
        val (size, scale) = RingBitmap.cappedSize(176)
        assertEquals(132, size)
        assertEquals(132f / 176f, scale, 0.0001f)
        val (native, nativeScale) = RingBitmap.cappedSize(44)
        assertEquals(44, native)
        assertEquals(1f, nativeScale, 0.0001f)
    }
}
