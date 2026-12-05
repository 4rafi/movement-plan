package com.rafi.movementplan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import com.rafi.movementplan.MainActivity
import com.rafi.movementplan.R
import androidx.core.content.ContextCompat

internal const val WIDGET_CARD_LIGHT = 0xFFF4F1EB.toInt()
internal const val WIDGET_CARD_DARK = 0xFF1F1C19.toInt()

internal fun walkLabel(walked: Int, target: Int, compact: Boolean): String {
    return if (compact) "$walked/$target" else "$walked/$target min"
}

/** Drop the " min" suffix on a narrow 4-cell slot or when the font scale would overflow 11.5sp. */
internal fun compactWalkLabel(context: Context, options: Bundle?): Boolean {
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
    val fontScale = context.resources.configuration.fontScale
    return fontScale >= 1.15f || width in 1 until 300
}

/**
 * The v1 RemoteViews card. Glance hosts these views so the launcher still
 * swaps the day and night colours without a round trip, and only Walk is a bitmap.
 */
internal object TodayWidgetRenderer {
    fun views(context: Context, state: TodaySnapshot, options: Bundle? = null): RemoteViews {
        val day = palette(context, night = false)
        val night = palette(context, night = true)
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_card_tint)
        views.setColorStateList(
            R.id.widget_root,
            "setBackgroundTintList",
            ColorStateList.valueOf(WIDGET_CARD_LIGHT),
            ColorStateList.valueOf(WIDGET_CARD_DARK),
        )
        bind(
            views,
            ringId = R.id.ring_log,
            iconId = R.id.icon_log,
            labelId = R.id.label_log,
            fraction = if (state.logDone) 1f else 0f,
            day = day,
            night = night,
            fast = false,
        )
        bind(
            views,
            ringId = R.id.ring_fast,
            iconId = R.id.icon_fast,
            labelId = R.id.label_fast,
            fraction = if (state.fastDone) 1f else 0f,
            day = day,
            night = night,
            fast = true,
        )
        bind(
            views,
            ringId = R.id.ring_train,
            iconId = R.id.icon_train,
            labelId = R.id.label_train,
            fraction = if (state.trainDone) 1f else 0f,
            day = day,
            night = night,
            fast = false,
        )
        val target = state.walkTargetMin.coerceAtLeast(1)
        val walked = state.walkMin.coerceAtLeast(0)
        val fraction = if (walked >= target) 1f else walked.toFloat() / target.toFloat()
        bind(
            views,
            ringId = R.id.ring_walk,
            iconId = R.id.icon_walk,
            labelId = R.id.label_walk,
            fraction = fraction,
            day = day,
            night = night,
            fast = false,
        )
        views.setTextViewText(
            R.id.label_walk,
            walkLabel(walked, target, compactWalkLabel(context, options)),
        )
        describeAndOpen(views, context, state, walked, target)
        return views
    }

    private fun bind(
        views: RemoteViews,
        ringId: Int,
        iconId: Int,
        labelId: Int,
        fraction: Float,
        day: Palette,
        night: Palette,
        fast: Boolean,
    ) {
        val done = fraction >= 1f
        val dayFill = if (fast) day.fastFill else day.done
        val nightFill = if (fast) night.fastFill else night.done
        if (fraction <= 0f || done) {
            views.setImageViewResource(
                ringId,
                if (done) R.drawable.widget_ring_solid else R.drawable.widget_ring_dashed,
            )
            views.setColorInt(
                ringId,
                "setColorFilter",
                if (done) dayFill else day.track,
                if (done) nightFill else night.track,
            )
        } else {
            views.setIcon(
                ringId,
                "setImageIcon",
                Icon.createWithBitmap(RingBitmap.create(day.metrics, fraction, dayFill, day.track)),
                Icon.createWithBitmap(RingBitmap.create(night.metrics, fraction, nightFill, night.track)),
            )
        }
        val dayGlyph = glyph(fraction, day)
        val nightGlyph = glyph(fraction, night)
        val dayLabel = label(fraction, day, fast)
        val nightLabel = label(fraction, night, fast)
        views.setColorInt(iconId, "setColorFilter", dayGlyph, nightGlyph)
        views.setColorInt(labelId, "setTextColor", dayLabel, nightLabel)
    }

    private fun glyph(fraction: Float, palette: Palette): Int = when {
        fraction >= 1f -> palette.glyphOn
        fraction > 0f -> palette.done
        else -> palette.glyphIdle
    }

    private fun label(fraction: Float, palette: Palette, fast: Boolean): Int = when {
        fraction >= 1f && fast -> palette.fastLabel
        fraction >= 1f -> palette.done
        else -> palette.labelIdle
    }

    private fun describeAndOpen(
        views: RemoteViews,
        context: Context,
        state: TodaySnapshot,
        walked: Int,
        target: Int,
    ) {
        views.setContentDescription(
            R.id.slot_log,
            context.getString(if (state.logDone) R.string.widget_cd_log_done else R.string.widget_cd_log_not),
        )
        views.setContentDescription(
            R.id.slot_fast,
            context.getString(if (state.fastDone) R.string.widget_cd_fast_done else R.string.widget_cd_fast_not),
        )
        views.setContentDescription(
            R.id.slot_train,
            context.getString(if (state.trainDone) R.string.widget_cd_train_done else R.string.widget_cd_train_not),
        )
        views.setContentDescription(
            R.id.slot_walk,
            context.getString(R.string.widget_cd_walk, walked, target),
        )
        views.setOnClickPendingIntent(R.id.slot_log, open(context, MainActivity.SECTION_LOG, 11))
        views.setOnClickPendingIntent(R.id.slot_fast, open(context, MainActivity.SECTION_FAST, 12))
        views.setOnClickPendingIntent(R.id.slot_train, open(context, MainActivity.SECTION_TRAIN, 13))
        views.setOnClickPendingIntent(R.id.slot_walk, open(context, MainActivity.SECTION_WALK, 14))
    }

    private data class Palette(
        val metrics: Context,
        val track: Int,
        val done: Int,
        val fastFill: Int,
        val fastLabel: Int,
        val labelIdle: Int,
        val glyphIdle: Int,
        val glyphOn: Int,
    )

    private fun palette(context: Context, night: Boolean): Palette {
        val themed = widgetPaletteContext(context, night)
        return Palette(
            metrics = themed,
            track = ContextCompat.getColor(themed, R.color.widget_ring_empty),
            done = ContextCompat.getColor(themed, R.color.widget_done),
            fastFill = ContextCompat.getColor(themed, R.color.widget_fast_done),
            fastLabel = ContextCompat.getColor(themed, R.color.widget_fast_label),
            labelIdle = ContextCompat.getColor(themed, R.color.widget_label_idle),
            glyphIdle = ContextCompat.getColor(themed, R.color.widget_glyph_idle),
            glyphOn = ContextCompat.getColor(themed, R.color.widget_glyph_on),
        )
    }

    private fun open(context: Context, section: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_SECTION, section)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

internal fun AppWidgetManager.safeUpdateAppWidget(appWidgetId: Int, views: android.widget.RemoteViews) {
    try {
        updateAppWidget(appWidgetId, views)
    } catch (failure: Exception) {
        Log.e("TodayWidget", "updateAppWidget failed for id=$appWidgetId", failure)
    }
}
