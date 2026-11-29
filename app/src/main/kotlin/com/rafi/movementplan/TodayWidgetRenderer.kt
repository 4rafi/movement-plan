package com.rafi.movementplan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
        val themed = widgetThemedContext(context)
        val track = ContextCompat.getColor(themed, R.color.widget_ring_empty)
        val done = ContextCompat.getColor(themed, R.color.widget_done)
        val fast = ContextCompat.getColor(themed, R.color.widget_fast_done)
        val labelIdle = ContextCompat.getColor(themed, R.color.widget_label_idle)
        val glyphIdle = ContextCompat.getColor(themed, R.color.widget_glyph_idle)
        val glyphOn = ContextCompat.getColor(themed, R.color.widget_glyph_on)
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        bind(
            views,
            R.id.ring_log,
            R.id.icon_log,
            R.id.label_log,
            if (state.logDone) 1f else 0f,
            done,
            track,
            if (state.logDone) done else labelIdle,
            if (state.logDone) glyphOn else glyphIdle,
            themed,
        )
        bind(
            views,
            R.id.ring_fast,
            R.id.icon_fast,
            R.id.label_fast,
            if (state.fastDone) 1f else 0f,
            fast,
            track,
            if (state.fastDone) fast else labelIdle,
            if (state.fastDone) glyphOn else glyphIdle,
            themed,
        )
        bind(
            views,
            R.id.ring_train,
            R.id.icon_train,
            R.id.label_train,
            if (state.trainDone) 1f else 0f,
            done,
            track,
            if (state.trainDone) done else labelIdle,
            if (state.trainDone) glyphOn else glyphIdle,
            themed,
        )
        val target = state.walkTargetMin.coerceAtLeast(1)
        val walked = state.walkMin.coerceAtLeast(0)
        val fraction = if (walked >= target) 1f else walked.toFloat() / target.toFloat()
        val walkDone = fraction >= 1f
        val walkGlyph = when {
            walkDone -> glyphOn
            fraction > 0f -> done
            else -> glyphIdle
        }
        bind(
            views,
            R.id.ring_walk,
            R.id.icon_walk,
            R.id.label_walk,
            fraction,
            done,
            track,
            if (walkDone) done else labelIdle,
            walkGlyph,
            themed,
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
