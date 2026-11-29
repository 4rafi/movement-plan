package com.rafi.movementplan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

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
            manager.updateAppWidget(id, views(context, state, manager.getAppWidgetOptions(id)))
        }
    }

    fun views(context: Context, state: TodaySnapshot, options: Bundle? = null): RemoteViews {
        val light = render(context, state, options, night = false)
        val dark = render(context, state, options, night = true)
        // API 31+ hosts pick the set that matches the launcher, so the card and rings stay together.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RemoteViews(light, dark)
        } else if (systemNightMode()) {
            dark
        } else {
            light
        }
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
        return views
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
        views.setImageViewBitmap(ringId, RingBitmap.create(context, fraction, fill, track))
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
