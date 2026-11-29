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
 * RemoteViews cannot draw a dashed ring or an arbitrary arc, so each circle is a bitmap.
 * A full fraction is a solid disc. Anything less is a dashed track plus a solid arc from 12 o'clock.
 */
internal object RingBitmap {
    fun create(context: Context, fraction: Float, fillColor: Int, trackColor: Int): Bitmap {
        val size = context.resources.getDimensionPixelSize(R.dimen.widget_circle).coerceAtLeast(1)
        val stroke = context.resources.getDimension(R.dimen.widget_ring_stroke)
        val dashOn = context.resources.getDimension(R.dimen.widget_dash_on)
        val dashGap = context.resources.getDimension(R.dimen.widget_dash_gap)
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
