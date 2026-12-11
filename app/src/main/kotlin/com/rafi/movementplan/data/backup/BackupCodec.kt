package com.rafi.movementplan.data.backup

import com.rafi.movementplan.data.db.DailyRecordEntity
import com.rafi.movementplan.data.db.PlanItemEntity
import com.rafi.movementplan.data.db.SettingsEntity
import com.rafi.movementplan.data.db.WalkSessionEntity
import com.rafi.movementplan.data.db.WeeklyWalkTargetEntity
import com.rafi.movementplan.data.db.WeightEntryEntity
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

class BackupFormatException(message: String) : IllegalArgumentException(message)

data class BackupDocument(
    val exportedAt: String,
    val settings: SettingsEntity,
    val dailyRecords: List<DailyRecordEntity>,
    val weightEntries: List<WeightEntryEntity>,
    val walkSessions: List<WalkSessionEntity>,
    val planItems: List<PlanItemEntity>,
    val weeklyWalkTargets: List<WeeklyWalkTargetEntity>,
    val version: Int = BackupCodec.VERSION,
) {
    /** Logged rows: daily marks, weights, and walks. Plan text is not an entry. */
    val entryCount: Int
        get() = dailyRecords.size + weightEntries.size + walkSessions.size
}

object BackupCodec {
    const val FORMAT = "movement-plan-backup"
    const val VERSION = 1

    /** SAF write mode that truncates an existing file instead of leaving a tail. */
    const val WRITE_MODE = "wt"

    fun readNotice(error: Throwable): String =
        if (error is BackupFormatException) "That file isn't a Movement Plan backup."
        else "Couldn't read the backup."

    fun restoreNotice(error: Throwable): String =
        if (error is BackupFormatException) "That file isn't a Movement Plan backup."
        else "Couldn't restore the backup."

    fun encode(document: BackupDocument): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", document.version)
        root.put("exportedAt", document.exportedAt)
        root.put("settings", settingsJson(document.settings))
        root.put("dailyRecords", JSONArray().apply { document.dailyRecords.forEach { put(dailyJson(it)) } })
        root.put("weightEntries", JSONArray().apply { document.weightEntries.forEach { put(weightJson(it)) } })
        root.put("walkSessions", JSONArray().apply { document.walkSessions.forEach { put(walkJson(it)) } })
        root.put("planItems", JSONArray().apply { document.planItems.forEach { put(planJson(it)) } })
        root.put("weeklyWalkTargets", JSONArray().apply { document.weeklyWalkTargets.forEach { put(weekJson(it)) } })
        return root.toString()
    }

    fun decode(text: String): BackupDocument {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw BackupFormatException("Not JSON")
        }
        if (root.optString("format") != FORMAT) {
            throw BackupFormatException("Wrong format")
        }
        val version = if (root.has("version")) root.optInt("version", -1) else -1
        if (version != VERSION) throw BackupFormatException("Unsupported backup version")
        val exportedAt = root.optString("exportedAt")
        try {
            OffsetDateTime.parse(exportedAt, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        } catch (_: Exception) {
            throw BackupFormatException("Missing export time")
        }
        if (!root.has("settings") || root.isNull("settings")) {
            throw BackupFormatException("Missing settings")
        }
        return BackupDocument(
            exportedAt = exportedAt,
            settings = settings(root.getJSONObject("settings")),
            dailyRecords = root.array("dailyRecords").map { daily(it) },
            weightEntries = root.array("weightEntries").map { weight(it) },
            walkSessions = root.array("walkSessions").map { walk(it) },
            planItems = root.array("planItems").map { plan(it) },
            weeklyWalkTargets = root.array("weeklyWalkTargets").map { week(it) },
            version = version,
        )
    }

    private fun JSONObject.array(name: String): List<JSONObject> {
        if (!has(name) || isNull(name)) throw BackupFormatException("Missing $name")
        val array = getJSONArray(name)
        return List(array.length()) { index ->
            array.optJSONObject(index) ?: throw BackupFormatException("Bad $name row")
        }
    }

    private fun settingsJson(row: SettingsEntity) = JSONObject().apply {
        put("heightCm", row.heightCm)
        put("goalWeightKg", row.goalWeightKg)
        put("units", row.units)
        put("theme", row.theme)
        put("weeklyWalkTargetMin", row.weeklyWalkTargetMin)
        put("walkSessionDefaultMin", row.walkSessionDefaultMin)
        put("autoStepUp", row.autoStepUp)
        put("setupComplete", row.setupComplete)
        put("planAnchorWeek", row.planAnchorWeek)
        put("v1LegacyDataCleared", row.v1LegacyDataCleared)
        put("lastBackupEpochMs", row.lastBackupEpochMs)
    }

    private fun settings(json: JSONObject) = SettingsEntity(
        heightCm = json.optionalDouble("heightCm"),
        goalWeightKg = json.optionalDouble("goalWeightKg"),
        units = json.optString("units", "METRIC"),
        theme = json.optString("theme", "LIGHT"),
        weeklyWalkTargetMin = json.optInt("weeklyWalkTargetMin", 90),
        walkSessionDefaultMin = json.optInt("walkSessionDefaultMin", 30),
        autoStepUp = json.optBoolean("autoStepUp", true),
        setupComplete = json.optBoolean("setupComplete", false),
        planAnchorWeek = json.optionalDate("planAnchorWeek"),
        v1LegacyDataCleared = json.optBoolean("v1LegacyDataCleared", false),
        lastBackupEpochMs = json.optionalLong("lastBackupEpochMs"),
    )

    private fun dailyJson(row: DailyRecordEntity) = JSONObject().apply {
        put("localDate", row.localDate)
        put("fasted", row.fasted)
        put("trainDone", row.trainDone)
        put("trainCompletedAtEpochMs", row.trainCompletedAtEpochMs)
    }

    private fun daily(json: JSONObject) = DailyRecordEntity(
        localDate = json.requireDate("localDate"),
        fasted = json.optBoolean("fasted", false),
        trainDone = json.optBoolean("trainDone", false),
        trainCompletedAtEpochMs = json.optionalLong("trainCompletedAtEpochMs"),
    )

    private fun weightJson(row: WeightEntryEntity) = JSONObject().apply {
        put("id", row.id)
        put("localDate", row.localDate)
        put("recordedAtEpochMs", row.recordedAtEpochMs)
        put("weightKg", row.weightKg)
        put("source", row.source)
    }

    private fun weight(json: JSONObject) = WeightEntryEntity(
        id = json.optLong("id", 0),
        localDate = json.requireDate("localDate"),
        recordedAtEpochMs = json.requiredLong("recordedAtEpochMs"),
        weightKg = json.requiredDouble("weightKg"),
        source = json.optString("source", "MANUAL"),
    )

    private fun walkJson(row: WalkSessionEntity) = JSONObject().apply {
        put("id", row.id)
        put("localDate", row.localDate)
        put("recordedAtEpochMs", row.recordedAtEpochMs)
        put("minutes", row.minutes)
        put("source", row.source)
    }

    private fun walk(json: JSONObject) = WalkSessionEntity(
        id = json.optLong("id", 0),
        localDate = json.requireDate("localDate"),
        recordedAtEpochMs = json.requiredLong("recordedAtEpochMs"),
        minutes = json.optInt("minutes", 0),
        source = json.optString("source", "MANUAL"),
    )

    private fun weekJson(row: WeeklyWalkTargetEntity) = JSONObject().apply {
        put("weekStart", row.weekStart)
        put("targetMin", row.targetMin)
    }

    private fun week(json: JSONObject) = WeeklyWalkTargetEntity(
        weekStart = json.requireDate("weekStart"),
        targetMin = json.optInt("targetMin", 90),
    )

    private fun planJson(row: PlanItemEntity) = JSONObject().apply {
        put("id", row.id)
        put("category", row.category)
        put("sortOrder", row.sortOrder)
        put("title", row.title)
        put("body", row.body)
        put("exerciseId", row.exerciseId)
        put("reps", row.reps)
        put("tempo", row.tempo)
        put("holdSec", row.holdSec)
        put("enabled", row.enabled)
        put("seedVersion", row.seedVersion)
        put("userModified", row.userModified)
    }

    private fun plan(json: JSONObject) = PlanItemEntity(
        id = json.requiredString("id"),
        category = json.optString("category"),
        sortOrder = json.optInt("sortOrder", 0),
        title = json.optString("title"),
        body = json.optString("body"),
        exerciseId = json.optionalString("exerciseId"),
        reps = json.optionalString("reps"),
        tempo = json.optionalString("tempo"),
        holdSec = json.optionalInt("holdSec"),
        enabled = json.optBoolean("enabled", true),
        seedVersion = json.optInt("seedVersion", 1),
        userModified = json.optBoolean("userModified", false),
    )

    private fun JSONObject.optionalString(name: String): String? =
        if (!has(name) || isNull(name)) null else getString(name)

    private fun JSONObject.optionalDouble(name: String): Double? =
        if (!has(name) || isNull(name)) null else getDouble(name)

    private fun JSONObject.optionalLong(name: String): Long? =
        if (!has(name) || isNull(name)) null else getLong(name)

    private fun JSONObject.optionalInt(name: String): Int? =
        if (!has(name) || isNull(name)) null else getInt(name)

    private val isoDate = Regex("""\d{4}-\d{2}-\d{2}""")

    private fun JSONObject.requireDate(name: String): String = parseDate(requiredString(name), name)

    private fun JSONObject.optionalDate(name: String): String? {
        val value = optionalString(name) ?: return null
        return parseDate(value, name)
    }

    private fun parseDate(value: String, name: String): String {
        if (!isoDate.matches(value)) throw BackupFormatException("Bad date $name")
        try {
            LocalDate.parse(value)
        } catch (_: Exception) {
            throw BackupFormatException("Bad date $name")
        }
        return value
    }

    private fun JSONObject.requiredString(name: String): String {
        val value = optionalString(name)
        if (value.isNullOrBlank()) throw BackupFormatException("Missing $name")
        return value
    }

    private fun JSONObject.requiredLong(name: String): Long {
        if (!has(name) || isNull(name)) throw BackupFormatException("Missing $name")
        return getLong(name)
    }

    private fun JSONObject.requiredDouble(name: String): Double {
        if (!has(name) || isNull(name)) throw BackupFormatException("Missing $name")
        return getDouble(name)
    }
}
