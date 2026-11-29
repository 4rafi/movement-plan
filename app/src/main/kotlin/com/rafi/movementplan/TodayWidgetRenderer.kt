package com.rafi.movementplan

import android.util.Log
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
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

internal object TodayWidgetRenderer {
    fun refresh(context: Context, snapshot: TodaySnapshot? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, TodayWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        val state = snapshot ?: WidgetStateStore.load(context)
        for (id in ids) {
            try {
                manager.safeUpdateAppWidget(id, views(context, state, manager.getAppWidgetOptions(id)))
            } catch (failure: Exception) {
                Log.e("TodayWidget", "Widget update failed for id=$id", failure)
            }
        }
    }

    fun views(context: Context, state: TodaySnapshot, options: Bundle? = null): RemoteViews {
        // RemoteViews(RemoteViews, RemoteViews) is landscape/portrait, not light/dark.
        // API 31+ uses one layout whose colours follow the launcher's night mode.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            renderNightAware(context, state, options)
        } else if (systemNightMode()) {
            render(context, state, options, night = true)
        } else {
            render(context, state, options, night = false)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun renderNightAware(
        context: Context,
        state: TodaySnapshot,
        options: Bundle?,
    ): RemoteViews {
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
        bindNightAware(
            views,
            ringId = R.id.ring_log,
            iconId = R.id.icon_log,
            labelId = R.id.label_log,
            dayFraction = if (state.logDone) 1f else 0f,
            nightFraction = if (state.logDone) 1f else 0f,
            dayFill = day.done,
            nightFill = night.done,
            dayTrack = day.track,
            nightTrack = night.track,
            dayLabel = if (state.logDone) day.done else day.labelIdle,
            nightLabel = if (state.logDone) night.done else night.labelIdle,
            dayGlyph = if (state.logDone) day.glyphOn else day.glyphIdle,
            nightGlyph = if (state.logDone) night.glyphOn else night.glyphIdle,
            dayMetrics = day.metrics,
            nightMetrics = night.metrics,
        )
        bindNightAware(
            views,
            ringId = R.id.ring_fast,
            iconId = R.id.icon_fast,
            labelId = R.id.label_fast,
            dayFraction = if (state.fastDone) 1f else 0f,
            nightFraction = if (state.fastDone) 1f else 0f,
            dayFill = day.fastFill,
            nightFill = night.fastFill,
            dayTrack = day.track,
            nightTrack = night.track,
            dayLabel = if (state.fastDone) day.fastLabel else day.labelIdle,
            nightLabel = if (state.fastDone) night.fastLabel else night.labelIdle,
            dayGlyph = if (state.fastDone) day.glyphOn else day.glyphIdle,
            nightGlyph = if (state.fastDone) night.glyphOn else night.glyphIdle,
            dayMetrics = day.metrics,
            nightMetrics = night.metrics,
        )
        bindNightAware(
            views,
            ringId = R.id.ring_train,
            iconId = R.id.icon_train,
            labelId = R.id.label_train,
            dayFraction = if (state.trainDone) 1f else 0f,
            nightFraction = if (state.trainDone) 1f else 0f,
            dayFill = day.done,
            nightFill = night.done,
            dayTrack = day.track,
            nightTrack = night.track,
            dayLabel = if (state.trainDone) day.done else day.labelIdle,
            nightLabel = if (state.trainDone) night.done else night.labelIdle,
            dayGlyph = if (state.trainDone) day.glyphOn else day.glyphIdle,
            nightGlyph = if (state.trainDone) night.glyphOn else night.glyphIdle,
            dayMetrics = day.metrics,
            nightMetrics = night.metrics,
        )
        val target = state.walkTargetMin.coerceAtLeast(1)
        val walked = state.walkMin.coerceAtLeast(0)
        val fraction = if (walked >= target) 1f else walked.toFloat() / target.toFloat()
        val dayWalkGlyph = when {
            fraction >= 1f -> day.glyphOn
            fraction > 0f -> day.done
            else -> day.glyphIdle
        }
        val nightWalkGlyph = when {
            fraction >= 1f -> night.glyphOn
            fraction > 0f -> night.done
            else -> night.glyphIdle
        }
        bindNightAware(
            views,
            ringId = R.id.ring_walk,
            iconId = R.id.icon_walk,
            labelId = R.id.label_walk,
            dayFraction = fraction,
            nightFraction = fraction,
            dayFill = day.done,
            nightFill = night.done,
            dayTrack = day.track,
            nightTrack = night.track,
            dayLabel = if (fraction >= 1f) day.done else day.labelIdle,
            nightLabel = if (fraction >= 1f) night.done else night.labelIdle,
            dayGlyph = dayWalkGlyph,
            nightGlyph = nightWalkGlyph,
            dayMetrics = day.metrics,
            nightMetrics = night.metrics,
        )
        views.setTextViewText(
            R.id.label_walk,
            walkLabel(walked, target, compactWalkLabel(context, options)),
        )
        describeAndOpen(views, context, state, walked, target)
        return views
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun bindNightAware(
        views: RemoteViews,
        ringId: Int,
        iconId: Int,
        labelId: Int,
        dayFraction: Float,
        nightFraction: Float,
        dayFill: Int,
        nightFill: Int,
        dayTrack: Int,
        nightTrack: Int,
        dayLabel: Int,
        nightLabel: Int,
        dayGlyph: Int,
        nightGlyph: Int,
        dayMetrics: Context,
        nightMetrics: Context,
    ) {
        val dayDone = dayFraction >= 1f
        val nightDone = nightFraction >= 1f
        val sharedVector = (dayFraction <= 0f || dayDone) &&
            (nightFraction <= 0f || nightDone) &&
            dayDone == nightDone
        if (sharedVector) {
            views.setImageViewResource(
                ringId,
                if (dayDone) R.drawable.widget_ring_solid else R.drawable.widget_ring_dashed,
            )
            views.setColorInt(
                ringId,
                "setColorFilter",
                if (dayDone) dayFill else dayTrack,
                if (nightDone) nightFill else nightTrack,
            )
        } else {
            views.setIcon(
                ringId,
                "setImageIcon",
                Icon.createWithBitmap(RingBitmap.create(dayMetrics, dayFraction, dayFill, dayTrack)),
                Icon.createWithBitmap(RingBitmap.create(nightMetrics, nightFraction, nightFill, nightTrack)),
            )
        }
        views.setColorInt(iconId, "setColorFilter", dayGlyph, nightGlyph)
        views.setColorInt(labelId, "setTextColor", dayLabel, nightLabel)
    }

    private fun render(
        context: Context,
        state: TodaySnapshot,
        options: Bundle?,
        night: Boolean,
    ): RemoteViews {
        val palette = palette(context, night)
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        views.setInt(R.id.widget_root, "setBackgroundResource", palette.card)
        bind(
            views,
            R.id.ring_log,
            R.id.icon_log,
            R.id.label_log,
            if (state.logDone) 1f else 0f,
            palette.done,
            palette.track,
            if (state.logDone) palette.done else palette.labelIdle,
            if (state.logDone) palette.glyphOn else palette.glyphIdle,
            palette.metrics,
        )
        bind(
            views,
            R.id.ring_fast,
            R.id.icon_fast,
            R.id.label_fast,
            if (state.fastDone) 1f else 0f,
            palette.fastFill,
            palette.track,
            if (state.fastDone) palette.fastLabel else palette.labelIdle,
            if (state.fastDone) palette.glyphOn else palette.glyphIdle,
            palette.metrics,
        )
        bind(
            views,
            R.id.ring_train,
            R.id.icon_train,
            R.id.label_train,
            if (state.trainDone) 1f else 0f,
            palette.done,
            palette.track,
            if (state.trainDone) palette.done else palette.labelIdle,
            if (state.trainDone) palette.glyphOn else palette.glyphIdle,
            palette.metrics,
        )
        val target = state.walkTargetMin.coerceAtLeast(1)
        val walked = state.walkMin.coerceAtLeast(0)
        val fraction = if (walked >= target) 1f else walked.toFloat() / target.toFloat()
        val walkDone = fraction >= 1f
        val walkGlyph = when {
            walkDone -> palette.glyphOn
            fraction > 0f -> palette.done
            else -> palette.glyphIdle
        }
        bind(
            views,
            R.id.ring_walk,
            R.id.icon_walk,
            R.id.label_walk,
            fraction,
            palette.done,
            palette.track,
            if (walkDone) palette.done else palette.labelIdle,
            walkGlyph,
            palette.metrics,
        )
        views.setTextViewText(
            R.id.label_walk,
            walkLabel(walked, target, compactWalkLabel(context, options)),
        )
        describeAndOpen(views, context, state, walked, target)
        return views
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
        val card: Int,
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
            card = if (night) R.drawable.widget_card_bg_dark else R.drawable.widget_card_bg_light,
            track = ContextCompat.getColor(themed, R.color.widget_ring_empty),
            done = ContextCompat.getColor(themed, R.color.widget_done),
            fastFill = ContextCompat.getColor(themed, R.color.widget_fast_done),
            fastLabel = ContextCompat.getColor(themed, R.color.widget_fast_label),
            labelIdle = ContextCompat.getColor(themed, R.color.widget_label_idle),
            glyphIdle = ContextCompat.getColor(themed, R.color.widget_glyph_idle),
            glyphOn = ContextCompat.getColor(themed, R.color.widget_glyph_on),
        )
    }

    private fun bind(
        views: RemoteViews,
        ringId: Int,
        iconId: Int,
        labelId: Int,
        fraction: Float,
        fill: Int,
        track: Int,
        labelColor: Int,
        glyphColor: Int,
        context: Context,
    ) {
        if (fraction <= 0f || fraction >= 1f) {
            views.setImageViewResource(
                ringId,
                if (fraction >= 1f) R.drawable.widget_ring_solid else R.drawable.widget_ring_dashed,
            )
            views.setInt(ringId, "setColorFilter", if (fraction >= 1f) fill else track)
        } else {
            views.setImageViewBitmap(ringId, RingBitmap.create(context, fraction, fill, track))
        }
        views.setInt(iconId, "setColorFilter", glyphColor)
        views.setTextColor(labelId, labelColor)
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

internal fun AppWidgetManager.safeUpdateAppWidget(appWidgetId: Int, views: RemoteViews) {
    try {
        updateAppWidget(appWidgetId, views)
    } catch (failure: Exception) {
        Log.e("TodayWidget", "updateAppWidget failed for id=$appWidgetId", failure)
    }
}
