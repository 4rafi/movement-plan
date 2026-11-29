package com.rafi.movementplan

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

internal data class TodaySnapshot(
    val date: String,
    val weekStart: String,
    val logDone: Boolean,
    val fastDone: Boolean,
    val trainDone: Boolean,
    val walkMin: Int,
    val walkTargetMin: Int,
) {
    /**
     * A new local day clears Log, Fast, and Train. Walk minutes stay until [weekStart]
     * is no longer the Monday of [todayWeekStart].
     */
    fun forToday(today: String, todayWeekStart: String): TodaySnapshot {
        val effectiveWeek = if (DATE.matches(weekStart)) weekStart else weekStartFromIso(date)
        val sameDay = date == today
        val sameWeek = effectiveWeek == todayWeekStart
        if (sameDay && sameWeek) return this
        return copy(
            date = today,
            weekStart = if (sameWeek) effectiveWeek else todayWeekStart,
            logDone = sameDay && logDone,
            fastDone = sameDay && fastDone,
            trainDone = sameDay && trainDone,
            walkMin = if (sameWeek) walkMin.coerceAtLeast(0) else 0,
            walkTargetMin = walkTargetMin.coerceAtLeast(1),
        )
    }

    companion object {
        /** Empty-widget fallback. The page's WALK_TARGET_MIN is what gets pushed. */
        const val DEFAULT_TARGET_MIN = 90

        fun empty(today: String, weekStart: String = localWeekStart()) = TodaySnapshot(
            date = today,
            weekStart = weekStart,
            logDone = false,
            fastDone = false,
            trainDone = false,
            walkMin = 0,
            walkTargetMin = DEFAULT_TARGET_MIN,
        )
    }
}

private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

internal fun localToday(calendar: Calendar = Calendar.getInstance()): String {
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH),
    )
}

/** Monday of the local week, matching the page's weekStartISO. Sunday belongs to the previous Monday. */
internal fun localWeekStart(calendar: Calendar = Calendar.getInstance()): String {
    val cal = calendar.clone() as Calendar
    cal.set(Calendar.HOUR_OF_DAY, 12)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val delta = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> -6
        else -> Calendar.MONDAY - cal.get(Calendar.DAY_OF_WEEK)
    }
    cal.add(Calendar.DAY_OF_MONTH, delta)
    return localToday(cal)
}

internal fun weekStartFromIso(iso: String): String {
    if (!DATE.matches(iso)) return localWeekStart()
    val parts = iso.split("-")
    val cal = Calendar.getInstance()
    cal.set(Calendar.YEAR, parts[0].toInt())
    cal.set(Calendar.MONTH, parts[1].toInt() - 1)
    cal.set(Calendar.DAY_OF_MONTH, parts[2].toInt())
    cal.set(Calendar.HOUR_OF_DAY, 12)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return localWeekStart(cal)
}

/**
 * Snapshot written by [WidgetBridge]. Keys match the JSON fields the page sends.
 * Existing weight and settings data live in the WebView and are not stored here.
 */
internal object WidgetStateStore {
    const val PREFS = "movement_plan_widget"

    private const val KEY_DATE = "date"
    private const val KEY_WEEK_START = "weekStart"
    private const val KEY_LOG = "logDone"
    private const val KEY_FAST = "fastDone"
    private const val KEY_TRAIN = "trainDone"
    private const val KEY_WALK_MIN = "walkMin"
    private const val KEY_WALK_TARGET = "walkTargetMin"

    fun save(context: Context, json: String): TodaySnapshot? {
        val snapshot = parse(json) ?: return null
        val wrote = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DATE, snapshot.date)
            .putString(KEY_WEEK_START, snapshot.weekStart)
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
        val week = localWeekStart()
        return try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val date = prefs.getString(KEY_DATE, "").orEmpty()
            val storedWeek = prefs.getString(KEY_WEEK_START, "").orEmpty()
            TodaySnapshot(
                date = date,
                weekStart = if (DATE.matches(storedWeek)) storedWeek else weekStartFromIso(date),
                logDone = prefs.getBoolean(KEY_LOG, false),
                fastDone = prefs.getBoolean(KEY_FAST, false),
                trainDone = prefs.getBoolean(KEY_TRAIN, false),
                walkMin = prefs.getInt(KEY_WALK_MIN, 0).coerceAtLeast(0),
                walkTargetMin = prefs.getInt(KEY_WALK_TARGET, TodaySnapshot.DEFAULT_TARGET_MIN)
                    .coerceAtLeast(1),
            ).forToday(today, week)
        } catch (locked: IllegalStateException) {
            // Credential storage is unavailable before the first unlock after boot.
            TodaySnapshot.empty(today, week)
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
        val weekRaw = obj.optString("weekStart", "")
        val weekStart = if (DATE.matches(weekRaw)) weekRaw else weekStartFromIso(date)
        return TodaySnapshot(
            date = date,
            weekStart = weekStart,
            logDone = obj.optBoolean("logDone", false),
            fastDone = obj.optBoolean("fastDone", false),
            trainDone = obj.optBoolean("trainDone", false),
            walkMin = minutes.toInt(),
            walkTargetMin = target.toInt().coerceAtLeast(1),
        )
    }
}
