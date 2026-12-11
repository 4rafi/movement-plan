package com.rafi.movementplan.motion

/** One capsule the player draws in a joint's local space. */
data class BodySegment(
    val joint: String,
    val from: Vec3,
    val to: Vec3,
    val radius: Float,
    val depthScale: Float,
    val pulse: Boolean,
)

/**
 * Which capsules and joint spheres the mannequin draws.
 * Torso bones use overlapping spans so the chest reads as one rounded volume.
 * Limb bones run from the joint to its child, or to the joint's end point.
 */
object MannequinBody {
    val LIMB_JOINTS = setOf(
        "shoulder_l", "elbow_l", "wrist_l", "shoulder_r", "elbow_r", "wrist_r",
        "hip_l", "knee_l", "ankle_l", "hip_r", "knee_r", "ankle_r",
    )

    private val TORSO = mapOf(
        "pelvis" to (Vec3(0f, -0.04f, 0f) to Vec3(0f, 0.11f, 0f)),
        "spine_lower" to (Vec3(0f, -0.01f, 0f) to Vec3(0f, 0.21f, 0f)),
        "spine_upper" to (Vec3(0f, 0f, 0f) to Vec3(0f, 0.175f, 0f)),
        "neck" to (Vec3(0f, -0.02f, 0f) to Vec3(0f, 0.055f, 0f)),
    )

    fun segments(skeleton: SkeletonFile): List<BodySegment> {
        val children = skeleton.joints.groupBy { it.parent }
        val result = ArrayList<BodySegment>()
        skeleton.joints.forEach { joint ->
            when {
                joint.shape == "ellipsoid" || joint.name == "head" -> Unit
                joint.name in TORSO -> {
                    val span = TORSO.getValue(joint.name)
                    result += BodySegment(
                        joint = joint.name,
                        from = span.first,
                        to = span.second,
                        radius = joint.radius,
                        depthScale = joint.depthScale,
                        pulse = joint.name == "spine_lower",
                    )
                }
                else -> {
                    val child = children[joint.name]?.firstOrNull()
                    val end = child?.offset ?: joint.end
                    if (end != null && end.length() > 0.001f) {
                        result += BodySegment(
                            joint = joint.name,
                            from = Vec3(0f, 0f, 0f),
                            to = end,
                            radius = joint.radius,
                            depthScale = joint.depthScale,
                            pulse = false,
                        )
                    }
                }
            }
        }
        result += BodySegment(
            joint = "spine_upper",
            from = Vec3(-0.145f, 0.185f, 0f),
            to = Vec3(0.145f, 0.185f, 0f),
            radius = 0.044f,
            depthScale = 1f,
            pulse = false,
        )
        return result
    }
}
