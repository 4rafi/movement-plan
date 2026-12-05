package com.rafi.movementplan.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import com.rafi.movementplan.R

/** A context locked to light or dark so colour lookups cannot follow a different configuration. */
internal fun widgetPaletteContext(context: Context, night: Boolean): Context {
    val config = Configuration(context.resources.configuration)
    val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
    return context.createConfigurationContext(config)
}

/**
 * Only the Walk progress arc is a bitmap. Log, Fast, and Train use tinted vectors.
 * Capped at 132 px so an xxxhdpi slot cannot grow the binder payload.
 */
internal object RingBitmap {
    internal const val MAX_PX = 132

    /**
     * Bitmap edge in px, and the factor to apply to stroke and dash.
     * Above [MAX_PX] the bitmap is capped and the stroke shrinks by the same
     * ratio, so the ImageView's scale-up matches the native stroke from aa701f7.
     */
    internal fun cappedSize(nativePx: Int): Pair<Int, Float> {
        val native = nativePx.coerceAtLeast(1)
        val size = native.coerceAtMost(MAX_PX)
        return size to (size.toFloat() / native.toFloat())
    }

    fun create(context: Context, fraction: Float, fillColor: Int, trackColor: Int): Bitmap {
        val native = context.resources.getDimensionPixelSize(R.dimen.widget_circle).coerceAtLeast(1)
        val (size, scale) = cappedSize(native)
        val stroke = context.resources.getDimension(R.dimen.widget_ring_stroke) * scale
        val dashOn = context.resources.getDimension(R.dimen.widget_dash_on) * scale
        val dashGap = context.resources.getDimension(R.dimen.widget_dash_gap) * scale
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.density = context.resources.displayMetrics.densityDpi
        val canvas = Canvas(bitmap)
        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped >= 1f) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            }
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 0.5f, fill)
            return bitmap
        }
        val inset = stroke / 2f + 0.5f
        val oval = RectF(inset, inset, size - inset, size - inset)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = trackColor
            strokeCap = Paint.Cap.BUTT
            pathEffect = DashPathEffect(floatArrayOf(dashOn, dashGap), 0f)
        }
        canvas.drawArc(oval, 0f, 360f, false, track)
        if (clamped > 0f) {
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = fillColor
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(oval, -90f, 360f * clamped, false, arc)
        }
        return bitmap
    }
}
