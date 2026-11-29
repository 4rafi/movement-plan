package com.rafi.movementplan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

internal object TodayWidgetRenderer {
    fun refresh(context: Context, snapshot: TodaySnapshot? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidgetProvider::class.java))
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, views(context, snapshot ?: WidgetStateStore.load(context)))
    }

    fun views(context: Context, state: TodaySnapshot): RemoteViews {
        val themed = widgetThemedContext(context)
        val track = ContextCompat.getColor(themed, R.color.widget_ring_empty)
        val done = ContextCompat.getColor(themed, R.color.widget_done)
        val fast = ContextCompat.getColor(themed, R.color.widget_fast_done)
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        bind(views, R.id.ring_log, if (state.logDone) 1f else 0f, done, track, themed)
        bind(views, R.id.ring_fast, if (state.fastDone) 1f else 0f, fast, track, themed)
        bind(views, R.id.ring_train, if (state.trainDone) 1f else 0f, done, track, themed)
        val target = state.walkTargetMin.coerceAtLeast(1)
        val walked = state.walkMin.coerceAtLeast(0)
        val fraction = if (walked >= target) 1f else walked.toFloat() / target.toFloat()
        bind(views, R.id.ring_walk, fraction, done, track, themed)
        views.setTextViewText(R.id.label_walk, "$walked/$target min")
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
        viewId: Int,
        fraction: Float,
        fill: Int,
        track: Int,
        context: Context,
    ) {
        views.setImageViewBitmap(viewId, RingBitmap.create(context, fraction, fill, track))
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
