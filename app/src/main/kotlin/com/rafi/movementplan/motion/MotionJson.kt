package com.rafi.movementplan.motion

import org.json.JSONArray
import org.json.JSONObject

object MotionJson {
    fun parseSkeleton(text: String): SkeletonFile {
        val root = JSONObject(text)
        if (root.optString("format") != "mp-skeleton") error("Not a skeleton file")
        val rest = vec3(root.getJSONArray("rootRestPosition"))
        val joints = root.getJSONArray("joints")
        return SkeletonFile(
            id = root.getString("id"),
            version = root.getString("version"),
            rootRestPosition = rest,
            joints = List(joints.length()) { index -> joint(joints.getJSONObject(index)) },
        )
    }

    fun parseClip(text: String): MotionClip {
        val root = JSONObject(text)
        if (root.optString("format") != "mp-motion") error("Not a motion file")
        val base = linkedMapOf<String, Vec3>()
        val baseJson = root.optJSONObject("base") ?: JSONObject()
        baseJson.keys().forEach { name ->
            base[name] = vec3(baseJson.getJSONArray(name))
        }
        val tracks = linkedMapOf<String, List<MotionKeyframe>>()
        val trackJson = root.getJSONObject("tracks")
        trackJson.keys().forEach { name ->
            tracks[name] = keys(trackJson.getJSONArray(name))
        }
        val rootBlock = root.optJSONObject("root")
        val presets = linkedMapOf<String, CameraAngles>()
        val camera = root.optJSONObject("camera")
        val presetJson = camera?.optJSONObject("presets")
        presetJson?.keys()?.forEach { name ->
            val item = presetJson.getJSONObject(name)
            presets[name] = CameraAngles(
                azimuth = item.optDouble("azimuth", 0.0).toFloat(),
                elevation = item.optDouble("elevation", 5.0).toFloat(),
                margin = item.optDouble("margin", MotionSampler.CAMERA_MARGIN.toDouble()).toFloat(),
            )
        }
        val propsJson = root.optJSONArray("props") ?: JSONArray()
        val phasesJson = root.getJSONArray("phases")
        val workingJson = root.getJSONArray("working")
        return MotionClip(
            id = root.getString("id"),
            name = root.getString("name"),
            category = root.getString("category"),
            skeleton = root.getString("skeleton"),
            duration = root.getDouble("duration").toFloat(),
            loop = root.optBoolean("loop", true),
            rootKeys = if (rootBlock == null || !rootBlock.has("keys")) emptyList() else keys(rootBlock.getJSONArray("keys")),
            orientKeys = rootBlock?.optJSONArray("orient")?.let { keys(it) },
            base = base,
            tracks = tracks,
            working = List(workingJson.length()) { workingJson.getString(it) }.toSet(),
            phases = List(phasesJson.length()) { index ->
                val phase = phasesJson.getJSONObject(index)
                MotionPhase(
                    start = phase.getDouble("start").toFloat(),
                    end = phase.getDouble("end").toFloat(),
                    kind = phase.getString("kind"),
                    breath = phase.getString("breath"),
                    cue = phase.getString("cue"),
                )
            },
            props = List(propsJson.length()) { index ->
                val prop = propsJson.getJSONObject(index)
                val type = prop.getString("type")
                val anchorsJson = prop.optJSONArray("anchors")
                MotionProp(
                    type = type,
                    position = prop.optJSONArray("pos")?.let { vec3(it) } ?: Vec3(0f, 0f, 0f),
                    rotY = prop.optDouble("rotY", 0.0).toFloat(),
                    seatHeight = prop.optDouble("seatHeight", 0.4).toFloat(),
                    size = prop.optJSONArray("size")?.let { vec3(it) } ?: defaultPropSize(type),
                    anchors = if (anchorsJson == null) {
                        emptyList()
                    } else {
                        List(anchorsJson.length()) { anchorsJson.getString(it) }
                    },
                    beltSpeedKmh = prop.optDouble("beltSpeedKmh", 0.0).toFloat(),
                )
            },
            cameraDefault = camera?.optString("default", "threeQuarter")?.ifBlank { "threeQuarter" } ?: "threeQuarter",
            cameraPresets = presets,
            bellyPulse = root.optJSONObject("visualHint")?.optBoolean("bellyPulse", false) == true,
        )
    }

    fun parsePack(text: String): MotionPack {
        val root = JSONObject(text)
        if (root.optString("format") != "mp-motion-pack") error("Not a motion pack")
        val motions = root.getJSONArray("motions")
        val skeletons = root.getJSONArray("skeletons")
        val skeleton = skeletons.getJSONObject(0)
        return MotionPack(
            version = root.getString("version"),
            skeletonFile = skeleton.getString("file"),
            motionIds = List(motions.length()) { motions.getJSONObject(it).getString("id") },
        )
    }

    private fun joint(json: JSONObject) = SkeletonJoint(
        name = json.getString("name"),
        parent = if (json.isNull("parent")) null else json.getString("parent"),
        offset = vec3(json.getJSONArray("offset")),
        radius = json.optDouble("radius", 0.04).toFloat(),
        end = json.optJSONArray("end")?.let { vec3(it) },
        shape = json.optString("shape", "capsule"),
        depthScale = json.optDouble("depthScale", 1.0).toFloat(),
        radii = json.optJSONArray("radii")?.let { vec3(it) },
    )

    private fun keys(array: JSONArray): List<MotionKeyframe> = List(array.length()) { index ->
        val row = array.getJSONArray(index)
        MotionKeyframe(
            time = row.getDouble(0).toFloat(),
            value = vec3(row.getJSONArray(1)),
            ease = if (row.length() > 2) row.getString(2) else "inOutSine",
        )
    }

    private fun defaultPropSize(type: String) = when (type) {
        "wall" -> MotionProps.WALL_SIZE
        "bed" -> MotionProps.BED_SIZE
        else -> Vec3(0f, 0f, 0f)
    }

    private fun vec3(array: JSONArray) = Vec3(
        array.getDouble(0).toFloat(),
        array.getDouble(1).toFloat(),
        array.getDouble(2).toFloat(),
    )
}
