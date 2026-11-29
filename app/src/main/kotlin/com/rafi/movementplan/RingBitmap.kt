package com.rafi.movementplan

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF

/** System night mode. Pre-API 31 widgets use this one decision for every part of the card. */
internal fun systemNightMode(): Boolean {
    val mode = Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return mode == Configuration.UI_MODE_NIGHT_YES
}

/** A context locked to light or dark so colour lookups cannot follow a different configuration. */
internal fun widgetPaletteContext(context: Context, night: Boolean): Context {
    val config = Configuration(context.resources.configuration)
    val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
    return context.createConfigurationContext(config)
}

/**
 * Only the Walk progress arc is a bitmap. Log, Fast, and Train use tinted vectors.
 * The bitmap is capped so a 44dp ring does not become a 176px xxxhdpi parcel.
 */
internal object RingBitmap {
    private const val MAX_PX = 132

    fun create(context: Context, fraction: Float, fillColor: Int, trackColor: Int): Bitmap {
        val full = context.resources.getDimensionPixelSize(R.dimen.widget_circle).coerceAtLeast(1)
        val size = full.coerceAtMost(MAX_PX)
        val scale = size.toFloat() / full.toFloat()
        val stroke = context.resources.getDimension(R.dimen.widget_ring_stroke) * scale
        val dashOn = context.resources.getDimension(R.dimen.widget_dash_on) * scale
        val dashGap = context.resources.getDimension(R.dimen.widget_dash_gap) * scale
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val density = context.resources.displayMetrics.densityDpi
        bitmap.density = (density * size / full.toFloat()).toInt().coerceAtLeast(1)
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
