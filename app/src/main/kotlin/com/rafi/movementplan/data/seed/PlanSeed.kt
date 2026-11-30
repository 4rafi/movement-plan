package com.rafi.movementplan.data.seed

import android.content.Context
import com.rafi.movementplan.data.db.PlanItemEntity
import org.json.JSONObject

data class SessionTemplate(
    val id: String,
    val title: String,
    val detail: String,
    val itemIds: List<String>,
)

data class PlanSeed(
    val seedVersion: Int,
    val items: List<PlanItemEntity>,
    val sessions: Map<String, SessionTemplate>,
)

object PlanSeedLoader {
    fun load(context: Context): PlanSeed =
        load(context.assets.open("plan_seed.json").bufferedReader().use { it.readText() })

    fun load(json: String): PlanSeed {
        val root = JSONObject(json)
        val version = root.getInt("seedVersion")
        val itemsJson = root.getJSONArray("items")
        val items = buildList {
            for (i in 0 until itemsJson.length()) {
                val o = itemsJson.getJSONObject(i)
                add(
                    PlanItemEntity(
                        id = o.getString("id"),
                        category = o.getString("category"),
                        sortOrder = o.getInt("sortOrder"),
                        title = o.getString("title"),
                        body = o.optString("body", ""),
                        exerciseId = o.optString("exerciseId").ifBlank { null },
                        reps = o.optString("reps").ifBlank { null },
                        tempo = o.optString("tempo").ifBlank { null },
                        holdSec = if (!o.has("holdSec") || o.isNull("holdSec")) null else o.getInt("holdSec"),
                        enabled = o.optBoolean("enabled", true),
                        seedVersion = version,
                        userModified = false,
                    ),
                )
            }
        }
        val sessionsJson = root.getJSONObject("sessions")
        val sessions = buildMap {
            for (key in sessionsJson.keys()) {
                val o = sessionsJson.getJSONObject(key)
                val ids = o.getJSONArray("items")
                put(
                    key,
                    SessionTemplate(
                        id = key,
                        title = o.getString("title"),
                        detail = o.getString("detail"),
                        itemIds = List(ids.length()) { ids.getString(it) },
                    ),
                )
            }
        }
        return PlanSeed(version, items, sessions)
    }
}
