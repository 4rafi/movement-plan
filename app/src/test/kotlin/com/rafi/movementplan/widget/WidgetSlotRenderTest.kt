package com.rafi.movementplan.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.rafi.movementplan.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Robolectric render of the RemoteViews card inside a fixed slot. This is the
 * size Glance gives the card once the widget uses fillMaxSize. It is not a
 * launcher screenshot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSlotRenderTest {
    @Test
    fun cardFillsFourByOneAndLargerSlots() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = locateWidgetSource()
        assertTrue(source.readText().contains("GlanceModifier.fillMaxSize()"))
        val out = screenshotDir()
        val sample = TodaySnapshot(
            date = "2026-12-01",
            weekStart = "2026-11-30",
            logDone = true,
            fastDone = true,
            trainDone = false,
            walkMin = 40,
            walkTargetMin = 90,
        )
        val slots = listOf(
            "v2.1-4x1.png" to (250 to 80),
            "v2.1-5x1.png" to (320 to 80),
            "v2.1-4x2.png" to (250 to 160),
        )
        slots.forEach { (name, size) ->
            val bitmap = render(context, sample, size.first, size.second)
            write(File(out, name), bitmap)
            assertCardFills(bitmap)
        }
        val v1 = renderLayoutOnly(context, 250, 80)
        write(File(out, "v1.0.6-4x1.png"), v1)
        assertCardFills(v1)
        val circleDp = context.resources.getDimension(R.dimen.widget_circle) / context.resources.displayMetrics.density
        assertEquals(44f, circleDp, 0.5f)
    }

    private fun render(context: Context, state: TodaySnapshot, widthDp: Int, heightDp: Int): Bitmap {
        val options = Bundle().apply {
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
        }
        val views = TodayWidgetRenderer.views(context, state, options)
        val frame = FrameLayout(context)
        val applied = views.apply(context, frame)
        return draw(frame, applied, widthDp, heightDp)
    }

    private fun renderLayoutOnly(context: Context, widthDp: Int, heightDp: Int): Bitmap {
        val frame = FrameLayout(context)
        val applied = android.view.LayoutInflater.from(context).inflate(R.layout.widget_today, frame, false)
        return draw(frame, applied, widthDp, heightDp)
    }

    private fun draw(frame: FrameLayout, child: View, widthDp: Int, heightDp: Int): Bitmap {
        val metrics = frame.resources.displayMetrics
        val width = (widthDp * metrics.density).toInt()
        val height = (heightDp * metrics.density).toInt()
        frame.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(frame, ViewGroup.LayoutParams(width, height))
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        frame.measure(widthSpec, heightSpec)
        frame.layout(0, 0, width, height)
        assertEquals("root width", width, child.measuredWidth)
        assertEquals("root height", height, child.measuredHeight)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val background = child.background
        background?.setBounds(0, 0, width, height)
        background?.draw(canvas)
        child.draw(canvas)
        return bitmap
    }

    private fun assertCardFills(bitmap: Bitmap) {
        val mid = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        val side = bitmap.getPixel(12, bitmap.height / 2)
        val midAlpha = (mid ushr 24) and 0xFF
        val sideAlpha = (side ushr 24) and 0xFF
        assertTrue("center ${mid.toUInt().toString(16)} side ${side.toUInt().toString(16)} ${bitmap.width}x${bitmap.height}", midAlpha > 200 && sideAlpha > 200)
    }

    private fun write(file: File, bitmap: Bitmap) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun locateWidgetSource(): File {
        val candidates = listOf(
            File("src/main/kotlin/com/rafi/movementplan/widget/TodayWidget.kt"),
            File("app/src/main/kotlin/com/rafi/movementplan/widget/TodayWidget.kt"),
        )
        return candidates.first { it.exists() }
    }

    private fun screenshotDir(): File {
        var dir = locateWidgetSource().absoluteFile
        repeat(12) {
            if (File(dir, "settings.gradle.kts").exists()) {
                return File(dir, "docs/screenshots/v2.1")
            }
            dir = dir.parentFile ?: return File("docs/screenshots/v2.1")
        }
        return File("docs/screenshots/v2.1")
    }
}
