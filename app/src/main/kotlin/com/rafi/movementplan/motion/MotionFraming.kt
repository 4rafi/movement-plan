package com.rafi.movementplan.motion

import kotlin.math.max
import kotlin.math.min

/** World-space box the camera fits, including the floor and the top of the head. */
data class Aabb(val min: Vec3, val max: Vec3) {
    val center: Vec3 get() = (min + max) * 0.5f
    val size: Vec3 get() = max - min

    fun union(other: Aabb) = Aabb(
        Vec3(min(min.x, other.min.x), min(min.y, other.min.y), min(min.z, other.min.z)),
        Vec3(max(max.x, other.max.x), max(max.y, other.max.y), max(max.z, other.max.z)),
    )
}

object MotionFraming {
    /** One pose. The box always includes y = 0 so the feet are not cropped. */
    fun bounds(skeleton: SkeletonFile, pose: SampledPose, props: List<MotionProp>): Aabb {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var seeded = false
        fun grow(point: Vec3, radius: Float) {
            val x0 = point.x - radius
            val y0 = point.y - radius
            val z0 = point.z - radius
            val x1 = point.x + radius
            val y1 = point.y + radius
            val z1 = point.z + radius
            if (!seeded) {
                minX = x0
                minY = y0
                minZ = z0
                maxX = x1
                maxY = y1
                maxZ = z1
                seeded = true
            } else {
                minX = min(minX, x0)
                minY = min(minY, y0)
                minZ = min(minZ, z0)
                maxX = max(maxX, x1)
                maxY = max(maxY, y1)
                maxZ = max(maxZ, z1)
            }
        }
        skeleton.joints.forEach { joint ->
            val world = pose.joints[joint.name] ?: return@forEach
            if (joint.name == "head" || joint.shape == "ellipsoid") {
                val radii = joint.radii ?: Vec3(joint.radius, joint.radius, joint.radius)
                val centerLocal = joint.end?.times(0.5f) ?: Vec3(0f, radii.y, 0f)
                val center = world.position + world.rotation * centerLocal
                grow(center, max(radii.x, max(radii.y, radii.z)))
            } else {
                grow(world.position, joint.radius)
            }
        }
        MannequinBody.segments(skeleton).forEach { segment ->
            val world = pose.joints[segment.joint] ?: return@forEach
            grow(world.position + world.rotation * segment.from, segment.radius)
            grow(world.position + world.rotation * segment.to, segment.radius)
        }
        props.forEach { prop ->
            if (prop.type == "chair") {
                grow(prop.position + Vec3(0f, prop.seatHeight + 0.3f, 0f), 0.45f)
            }
            MotionProps.staticBounds(prop)?.let { extra ->
                grow(extra.min, 0f)
                grow(extra.max, 0f)
            }
            prop.anchors.forEach { anchor ->
                MotionProps.parseWorld(anchor)?.let { grow(it, 0.04f) }
            }
        }
        if (!seeded) return Aabb(Vec3(-0.2f, 0f, -0.2f), Vec3(0.2f, 0.2f, 0.2f))
        return Aabb(Vec3(minX, min(minY, 0f), minZ), Vec3(maxX, maxY, maxZ))
    }

    /** Union across the clip so a sit-to-stand still fits when the figure is tallest. */
    fun clipBounds(skeleton: SkeletonFile, clip: MotionClip): Aabb {
        val times = LinkedHashSet<Float>()
        times += 0f
        times += clip.duration * 0.5f
        times += clip.duration
        clip.rootKeys.forEach { times += it.time }
        clip.orientKeys?.forEach { times += it.time }
        clip.tracks.values.forEach { track -> track.forEach { times += it.time } }
        var box: Aabb? = null
        times.forEach { time ->
            val sample = bounds(skeleton, MotionSampler.pose(skeleton, clip, time), clip.props)
            box = box?.union(sample) ?: sample
        }
        return box ?: bounds(skeleton, MotionSampler.pose(skeleton, clip, 0f), clip.props)
    }
}
