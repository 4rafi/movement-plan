package com.rafi.movementplan.motion

import kotlin.math.PI
import kotlin.math.sin

object MotionSampler {
    const val CAMERA_MARGIN = 0.15f

    val DEFAULT_CAMERAS = mapOf(
        "front" to CameraAngles(0f, 5f, CAMERA_MARGIN),
        "side" to CameraAngles(90f, 5f, CAMERA_MARGIN),
        "threeQuarter" to CameraAngles(35f, 8f, CAMERA_MARGIN),
    )

    fun sampleQuat(keys: List<MotionKeyframe>, time: Float): Quat {
        if (keys.isEmpty()) return Quat.IDENTITY
        if (time <= keys.first().time) return MotionMath.eulerToQuat(keys.first().value)
        for (index in 0 until keys.lastIndex) {
            val a = keys[index]
            val b = keys[index + 1]
            if (time < a.time || time > b.time) continue
            val span = b.time - a.time
            val raw = if (span == 0f) 0f else (time - a.time) / span
            val u = MotionMath.ease(b.ease, raw)
            return MotionMath.slerp(MotionMath.eulerToQuat(a.value), MotionMath.eulerToQuat(b.value), u)
        }
        return MotionMath.eulerToQuat(keys.last().value)
    }

    fun sampleVec(keys: List<MotionKeyframe>, time: Float, fallback: Vec3): Vec3 {
        if (keys.isEmpty()) return fallback
        if (time <= keys.first().time) return keys.first().value
        for (index in 0 until keys.lastIndex) {
            val a = keys[index]
            val b = keys[index + 1]
            if (time < a.time || time > b.time) continue
            val span = b.time - a.time
            val raw = if (span == 0f) 0f else (time - a.time) / span
            val u = MotionMath.ease(b.ease, raw)
            return Vec3(
                a.value.x + (b.value.x - a.value.x) * u,
                a.value.y + (b.value.y - a.value.y) * u,
                a.value.z + (b.value.z - a.value.z) * u,
            )
        }
        return keys.last().value
    }

    fun pose(skeleton: SkeletonFile, clip: MotionClip, time: Float): SampledPose {
        val root = sampleVec(clip.rootKeys, time, skeleton.rootRestPosition)
        val worlds = LinkedHashMap<String, JointWorld>()
        for (joint in skeleton.joints) {
            val local = if (joint.name in clip.tracks) {
                sampleQuat(clip.tracks.getValue(joint.name), time)
            } else {
                MotionMath.eulerToQuat(clip.base[joint.name] ?: Vec3(0f, 0f, 0f))
            }
            val oriented = if (joint.parent == null && clip.orientKeys != null) {
                sampleQuat(clip.orientKeys, time) * local
            } else {
                local
            }
            val localRotation = oriented.toMat3()
            worlds[joint.name] = if (joint.parent == null) {
                JointWorld(localRotation, root)
            } else {
                val parent = worlds.getValue(joint.parent)
                JointWorld(
                    rotation = parent.rotation * localRotation,
                    position = parent.position + parent.rotation * joint.offset,
                )
            }
        }
        return SampledPose(root, worlds)
    }

    /**
     * Phase whose interval contains [time]. Touching endpoints belong to the
     * phase that starts there, so the cue changes when the new phase begins.
     */
    fun phase(clip: MotionClip, time: Float): MotionPhase {
        val hits = clip.phases.filter { time >= it.start && time <= it.end }
        return hits.maxByOrNull { it.start } ?: clip.phases.last()
    }

    fun bellyScale(clip: MotionClip, time: Float): Float {
        if (!clip.bellyPulse || clip.duration <= 0f) return 1f
        return 1f + 0.045f * sin((time / clip.duration) * 4.0 * PI).toFloat()
    }

    fun camera(clip: MotionClip, preset: String): CameraAngles =
        clip.cameraPresets[preset] ?: DEFAULT_CAMERAS.getValue(preset)

    fun presetKey(preset: CameraPreset): String = when (preset) {
        CameraPreset.Front -> "front"
        CameraPreset.Side -> "side"
        CameraPreset.ThreeQuarterFront -> "threeQuarter"
    }

    fun presetOf(name: String): CameraPreset = when (name) {
        "front" -> CameraPreset.Front
        "side" -> CameraPreset.Side
        else -> CameraPreset.ThreeQuarterFront
    }
}
