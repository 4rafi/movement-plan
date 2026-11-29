package com.rafi.movementplan

import android.content.Context
import android.content.res.Configuration
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(sdk = [33])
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
    }
}
