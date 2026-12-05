package com.rafi.movementplan.widget

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.PorterDuffColorFilter
import android.os.Bundle
import android.os.Parcel
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import com.rafi.movementplan.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The two-argument RemoteViews constructor is landscape/portrait. A light theme passed as the
 * first argument would show whenever the phone is sideways, even in night mode.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetNightModeTest {
    private val snapshot = TodaySnapshot(
        date = "2026-11-29",
        weekStart = "2026-11-23",
        logDone = true,
        fastDone = true,
        trainDone = false,
        walkMin = 60,
        walkTargetMin = 90,
    )

    @Test
    fun dayAndNightColoursDoNotFollowOrientation() {
        val context = RuntimeEnvironment.getApplication()
        val views = TodayWidgetRenderer.views(context, snapshot, null)
        assertNull(field(views, "mLandscape"))
        assertNull(field(views, "mPortrait"))

        assertEquals(LIGHT_TEAL, logLabel(views, night = false, landscape = false))
        assertEquals(DARK_TEAL, logLabel(views, night = true, landscape = false))
        assertEquals(LIGHT_TEAL, logLabel(views, night = false, landscape = true))
        assertEquals(DARK_TEAL, logLabel(views, night = true, landscape = true))
        assertEquals(WIDGET_CARD_LIGHT, cardTint(views, night = false, landscape = true))
        assertEquals(WIDGET_CARD_DARK, cardTint(views, night = true, landscape = false))
        assertEquals(LIGHT_FAST_LABEL, fastLabel(views, night = false, landscape = true))
        assertEquals(DARK_FAST, fastLabel(views, night = true, landscape = false))
        assertEquals("60/90 min", walkText(views, night = false, landscape = false))
    }

    @Test
    fun narrowSlotDropsTheMinuteSuffix() {
        val context = RuntimeEnvironment.getApplication()
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        }
        val views = TodayWidgetRenderer.views(context, snapshot, options)
        assertEquals("60/90", walkText(views, night = false, landscape = false))
        assertEquals(GLYPH_ON_LIGHT, glyphTint(views, night = false, landscape = true))
        assertEquals(GLYPH_ON_DARK, glyphTint(views, night = true, landscape = false))
        assertEquals(LIGHT_TEAL, imageTint(views, R.id.ring_log, night = false, landscape = false))
        assertEquals(DARK_TEAL, imageTint(views, R.id.ring_log, night = true, landscape = true))
        assertEquals(LIGHT_TRACK, imageTint(views, R.id.ring_train, night = false, landscape = true))
        assertEquals(DARK_TRACK, imageTint(views, R.id.ring_train, night = true, landscape = false))
    }

    @Test
    @Config(qualifiers = "xxxhdpi")
    fun serializedRemoteViewsStayUnderTheBinderLimit() {
        val context = RuntimeEnvironment.getApplication()
        val views = TodayWidgetRenderer.views(context, snapshot, null)
        val parcel = Parcel.obtain()
        try {
            views.writeToParcel(parcel, 0)
            val size = parcel.dataSize()
            println("RemoteViews payload bytes=$size")
            assertTrue("RemoteViews payload is $size bytes", size < 400 * 1024)
        } finally {
            parcel.recycle()
        }
    }

    private fun logLabel(views: RemoteViews, night: Boolean, landscape: Boolean): Int {
        return applied(views, night, landscape).findViewById<TextView>(R.id.label_log).currentTextColor
    }

    private fun fastLabel(views: RemoteViews, night: Boolean, landscape: Boolean): Int {
        return applied(views, night, landscape).findViewById<TextView>(R.id.label_fast).currentTextColor
    }

    private fun walkText(views: RemoteViews, night: Boolean, landscape: Boolean): String {
        return applied(views, night, landscape).findViewById<TextView>(R.id.label_walk).text.toString()
    }

    private fun cardTint(views: RemoteViews, night: Boolean, landscape: Boolean): Int {
        val root = applied(views, night, landscape)
        return root.backgroundTintList?.defaultColor ?: 0
    }

    private fun applied(views: RemoteViews, night: Boolean, landscape: Boolean): android.view.View {
        val base = RuntimeEnvironment.getApplication()
        val config = Configuration(base.resources.configuration)
        config.orientation = if (landscape) {
            Configuration.ORIENTATION_LANDSCAPE
        } else {
            Configuration.ORIENTATION_PORTRAIT
        }
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val themed = base.createConfigurationContext(config)
        return views.apply(themed, FrameLayout(themed))
    }

    private fun glyphTint(views: RemoteViews, night: Boolean, landscape: Boolean): Int {
        return imageTint(views, R.id.icon_log, night, landscape)
    }

    private fun imageTint(views: RemoteViews, id: Int, night: Boolean, landscape: Boolean): Int {
        val icon = applied(views, night, landscape).findViewById<ImageView>(id)
        val filter = icon.colorFilter as PorterDuffColorFilter
        val color = PorterDuffColorFilter::class.java.getDeclaredField("mColor")
        color.isAccessible = true
        return color.getInt(filter)
    }

    private fun field(target: Any, name: String): Any? {
        val field = RemoteViews::class.java.getDeclaredField(name)
        field.isAccessible = true
        return field.get(target)
    }

    companion object {
        private const val LIGHT_TEAL = 0xFF0F766E.toInt()
        private const val DARK_TEAL = 0xFF2DD4BF.toInt()
        private const val LIGHT_FAST_LABEL = 0xFFB45309.toInt()
        private const val DARK_FAST = 0xFFF59E0B.toInt()
        private const val GLYPH_ON_LIGHT = 0xFFFFFFFF.toInt()
        private const val GLYPH_ON_DARK = 0xFF1C1917.toInt()
        private const val LIGHT_TRACK = 0xFFD6D0C6.toInt()
        private const val DARK_TRACK = 0xFF4A4540.toInt()
    }
}
