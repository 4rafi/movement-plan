package com.rafi.movementplan

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

internal data class TodaySnapshot(
    val date: String,
    val logDone: Boolean,
    val fastDone: Boolean,
    val trainDone: Boolean,
    val walkMin: Int,
    val walkTargetMin: Int,
) {
    /** A snapshot from another local date is shown as nothing done. */
    fun forToday(today: String): TodaySnapshot {
        if (date == today) return this
        return empty(today)
    }

    companion object {
        /** Empty-widget fallback. The page's WALK_TARGET_MIN is what gets pushed. */
        const val DEFAULT_TARGET_MIN = 90

        fun empty(today: String) = TodaySnapshot(
            date = today,
            logDone = false,
            fastDone = false,
            trainDone = false,
            walkMin = 0,
            walkTargetMin = DEFAULT_TARGET_MIN,
        )
    }
}

internal fun localToday(calendar: Calendar = Calendar.getInstance()): String {
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH),
    )
}

/**
 * Snapshot written by [WidgetBridge]. Keys match the JSON fields the page sends.
 * Existing weight and settings data live in the WebView and are not stored here.
 */
internal object WidgetStateStore {
    const val PREFS = "movement_plan_widget"

    private const val KEY_DATE = "date"
    private const val KEY_LOG = "logDone"
    private const val KEY_FAST = "fastDone"
    private const val KEY_TRAIN = "trainDone"
    private const val KEY_WALK_MIN = "walkMin"
    private const val KEY_WALK_TARGET = "walkTargetMin"
    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

    fun save(context: Context, json: String): TodaySnapshot? {
        val snapshot = parse(json) ?: return null
        val wrote = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATE, snapshot.date)
            .putBoolean(KEY_LOG, snapshot.logDone)
            .putBoolean(KEY_FAST, snapshot.fastDone)
            .putBoolean(KEY_TRAIN, snapshot.trainDone)
            .putInt(KEY_WALK_MIN, snapshot.walkMin)
            .putInt(KEY_WALK_TARGET, snapshot.walkTargetMin)
            .commit()
        return if (wrote) snapshot else null
    }

    fun load(context: Context): TodaySnapshot {
        val today = localToday()
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            TodaySnapshot(
                date = prefs.getString(KEY_DATE, "").orEmpty(),
                logDone = prefs.getBoolean(KEY_LOG, false),
                fastDone = prefs.getBoolean(KEY_FAST, false),
                trainDone = prefs.getBoolean(KEY_TRAIN, false),
                walkMin = prefs.getInt(KEY_WALK_MIN, 0).coerceAtLeast(0),
                walkTargetMin = prefs.getInt(KEY_WALK_TARGET, TodaySnapshot.DEFAULT_TARGET_MIN)
                    .coerceAtLeast(1),
            ).forToday(today)
        } catch (locked: IllegalStateException) {
            // Credential storage is unavailable before the first unlock after boot.
            TodaySnapshot.empty(today)
        }
    }

    fun parse(json: String): TodaySnapshot? {
        val obj = try {
            JSONObject(json)
        } catch (bad: JSONException) {
            return null
        }
        val date = obj.optString("date", "")
        if (!DATE.matches(date)) return null
        val minutes = obj.optDouble("walkMin", 0.0)
        val target = obj.optDouble("walkTargetMin", TodaySnapshot.DEFAULT_TARGET_MIN.toDouble())
        if (!minutes.isFinite() || !target.isFinite() || minutes < 0.0 || target < 1.0) return null
        return TodaySnapshot(
            date = date,
            logDone = obj.optBoolean("logDone", false),
            fastDone = obj.optBoolean("fastDone", false),
            trainDone = obj.optBoolean("trainDone", false),
            walkMin = minutes.toInt(),
            walkTargetMin = target.toInt().coerceAtLeast(1),
        )
    }
}
