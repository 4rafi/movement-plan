package com.rafi.movementplan.motion

data class SkeletonJoint(
    val name: String,
    val parent: String?,
    val offset: Vec3,
    val radius: Float,
    val end: Vec3?,
    val shape: String,
    val depthScale: Float,
    val radii: Vec3?,
)

data class SkeletonFile(
    val id: String,
    val version: String,
    val rootRestPosition: Vec3,
    val joints: List<SkeletonJoint>,
)

data class MotionKeyframe(
    val time: Float,
    val value: Vec3,
    val ease: String,
)

data class MotionPhase(
    val start: Float,
    val end: Float,
    val kind: String,
    val breath: String,
    val cue: String,
)

data class MotionProp(
    val type: String,
    val position: Vec3,
    val rotY: Float,
    val seatHeight: Float,
    val size: Vec3 = Vec3(0f, 0f, 0f),
    val anchors: List<String> = emptyList(),
    val beltSpeedKmh: Float = 0f,
)

data class CameraAngles(
    val azimuth: Float,
    val elevation: Float,
    val margin: Float,
)

data class MotionClip(
    val id: String,
    val name: String,
    val category: String,
    val skeleton: String,
    val duration: Float,
    val loop: Boolean,
    val rootKeys: List<MotionKeyframe>,
    val orientKeys: List<MotionKeyframe>?,
    val base: Map<String, Vec3>,
    val tracks: Map<String, List<MotionKeyframe>>,
    val working: Set<String>,
    val phases: List<MotionPhase>,
    val props: List<MotionProp>,
    val cameraDefault: String,
    val cameraPresets: Map<String, CameraAngles>,
    val bellyPulse: Boolean,
)

data class MotionPack(
    val version: String,
    val skeletonFile: String,
    val motionIds: List<String>,
)

data class JointWorld(
    val rotation: Mat3,
    val position: Vec3,
)

data class SampledPose(
    val root: Vec3,
    val joints: Map<String, JointWorld>,
)

/** One expanded exercise card at a time, on every category that has a clip. */
object ActiveViewport {
    fun toggle(openId: String?, tappedId: String): String? =
        if (openId == tappedId) null else tappedId

    /** Session starts with the first exercise that has a clip expanded. */
    fun initialOpen(exerciseIds: List<String>): String? = exerciseIds.firstOrNull()
}

/** Advances the loop clock without a GL context. */
class PlaybackClock {
    var timeSec: Float = 0f
    var playing: Boolean = true
    var speed: Float = 1f

    fun advance(dtSec: Float, duration: Float, loop: Boolean) {
        if (!playing || duration <= 0f) return
        timeSec += dtSec.coerceAtLeast(0f) * speed
        if (loop) {
            timeSec %= duration
            if (timeSec < 0f) timeSec += duration
        } else if (timeSec >= duration) {
            timeSec = duration
            playing = false
        }
    }

    fun scrub(progress: Float, duration: Float) {
        timeSec = progress.coerceIn(0f, 1f) * duration
    }

    fun chooseSpeed(next: Float) {
        speed = if (next < 0.75f) 0.5f else 1f
    }
}
