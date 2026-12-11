package com.rafi.movementplan.motion

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MannequinGeometryTest {
    @Test
    fun verticalTorsoAlignYKeepsWidthAndDepth() {
        val up = MotionMath.alignY(Vec3(0f, 1f, 0f))
        assertVec(Vec3(1f, 0f, 0f), column(up, 0))
        assertVec(Vec3(0f, 1f, 0f), column(up, 1))
        assertVec(Vec3(0f, 0f, 1f), column(up, 2))
        assertRightHanded(up)

        val tilted = MotionMath.alignY(Vec3(0f, 0.96f, 0.28f))
        val widthAxis = column(tilted, 0)
        val depthAxis = column(tilted, 2)
        assertTrue("width stays on +X, was $widthAxis", widthAxis.x > 0.9f && abs(widthAxis.z) < 0.1f)
        assertTrue("depth stays on +Z, was $depthAxis", depthAxis.z > 0.9f && abs(depthAxis.x) < 0.1f)
        assertRightHanded(tilted)

        val from = Vec3(0f, -0.04f, 0f)
        val to = Vec3(0f, 0.11f, 0f)
        val placed = MotionMath.segmentMatrix(from, to, depthScale = 0.72f, belly = 1f)
        val centerY = 0.035f
        val widthPoint = MotionMath.transformPoint(placed, Vec3(0.115f, 0f, 0f))
        val depthPoint = MotionMath.transformPoint(placed, Vec3(0f, 0f, 0.115f))
        val along = MotionMath.transformPoint(placed, Vec3(0f, 0.2f, 0f))
        assertEquals(0.115f, widthPoint.x, 1e-4f)
        assertEquals(0f, widthPoint.z, 1e-4f)
        assertEquals(0f, depthPoint.x, 1e-4f)
        assertEquals(0.115f * 0.72f, depthPoint.z, 1e-4f)
        assertEquals(centerY, widthPoint.y, 1e-4f)
        assertEquals(centerY + 0.2f, along.y, 1e-4f)
    }

    @Test
    fun everyRenderedSegmentStaysWithinItsBonePlusRadius() {
        val library = MotionLibrary(context())
        val skeleton = library.skeleton()
        val segments = MannequinBody.segments(skeleton)
        assertEquals(17, segments.size)
        assertTrue(segments.none { it.joint == "head" })
        val byName = skeleton.joints.associateBy { it.name }
        val torso = setOf("pelvis", "spine_lower", "spine_upper", "neck")
        segments.forEach { segment ->
            val joint = byName.getValue(segment.joint)
            val verticalTorso = segment.joint in torso && abs(segment.from.x) < 1e-4f && abs(segment.to.x) < 1e-4f
            if (verticalTorso) {
                assertEquals(joint.radius, segment.radius, 0f)
                assertEquals(joint.depthScale, segment.depthScale, 0f)
            }
            if (segment.joint !in torso) {
                val child = skeleton.joints.firstOrNull { it.parent == segment.joint }
                assertEquals(child?.offset ?: joint.end, segment.to)
                assertEquals(0f, segment.from.length(), 0f)
                assertEquals(joint.radius, segment.radius, 0f)
                assertEquals(joint.depthScale, segment.depthScale, 0f)
            }
        }
        val pelvis = segments.first { it.joint == "pelvis" }
        assertEquals(0.115f, pelvis.radius, 0f)
        assertEquals(0.72f, pelvis.depthScale, 0f)
        assertEquals(0.15f, (pelvis.to - pelvis.from).length(), 1e-4f)
        val hip = segments.first { it.joint == "hip_l" }
        assertEquals(0.054f, hip.radius, 0f)
        assertEquals(0.43f, hip.to.length(), 1e-4f)
        val bar = segments.last()
        assertEquals("spine_upper", bar.joint)
        assertEquals(0.044f, bar.radius, 0f)
        assertEquals(0.29f, (bar.to - bar.from).length(), 1e-4f)

        val clips = library.pack().motionIds.map { MotionJson.parseClip(library.motionFile(it).json) }
        segments.forEach { segment ->
            val length = (segment.to - segment.from).length()
            val cylLen = MannequinGeometry.capsuleCylinderLength(length, segment.radius)
            val mesh = MannequinGeometry.capsule(segment.radius, cylLen)
            assertTrue("${segment.joint} winding", MannequinGeometry.outwardScore(mesh) > 0)
            assertRoundCaps(segment.joint, mesh, segment.radius, cylLen)
            clips.forEach { clip ->
                listOf(0f, clip.duration * 0.25f, clip.duration * 0.5f).forEach { time ->
                    assertInsideBone(segment, mesh, MotionSampler.pose(skeleton, clip, time))
                }
            }
        }
    }

    @Test
    fun framingReachesTheFloorAndTheTopOfTheHead() {
        val library = MotionLibrary(context())
        val skeleton = library.skeleton()
        val headJoint = skeleton.joints.first { it.name == "head" }
        library.pack().motionIds.forEach { id ->
            val clip = MotionJson.parseClip(library.motionFile(id).json)
            listOf("front", "side", "threeQuarter").forEach { preset ->
                assertEquals(0.15f, clip.cameraPresets.getValue(preset).margin, 0f)
            }
            val box = MotionFraming.clipBounds(skeleton, clip)
            assertTrue("$id minY ${box.min.y}", box.min.y <= 0f)
            val pose = MotionSampler.pose(skeleton, clip, 0f)
            val head = pose.joints.getValue("head")
            val center = head.position + head.rotation * (headJoint.end!! * 0.5f)
            val top = center.y + headJoint.radii!!.y
            assertTrue("$id maxY ${box.max.y} head top $top", box.max.y + 1e-3f >= top)
        }
        assertEquals(0.15f, MotionSampler.CAMERA_MARGIN, 0f)
        assertEquals(0.15f, MotionSampler.DEFAULT_CAMERAS.getValue("threeQuarter").margin, 0f)

        val stand = MotionJson.parseClip(library.motionFile("sit-to-stand").json)
        val standing = MotionSampler.pose(skeleton, stand, 3.2f)
        val standingHead = standing.joints.getValue("head")
        val standingTop = (standingHead.position + standingHead.rotation * (headJoint.end!! * 0.5f)).y + headJoint.radii!!.y
        val standBox = MotionFraming.clipBounds(skeleton, stand)
        assertTrue("standing head $standingTop box ${standBox.max.y}", standBox.max.y + 1e-3f >= standingTop)
        assertTrue(standBox.min.y <= 0f)
    }

    private fun assertRoundCaps(name: String, mesh: MannequinGeometry.Mesh, radius: Float, cylLen: Float) {
        val half = cylLen * 0.5f
        var side = 0f
        var cap = 0f
        val positions = mesh.positions
        var index = 0
        while (index < positions.size) {
            val radial = hypot(positions[index], positions[index + 2])
            if (radial > side) side = radial
            val axial = abs(positions[index + 1]) - half
            if (axial > cap) cap = axial
            index += 3
        }
        assertEquals("$name cap radius", radius, side, 1e-4f)
        assertEquals("$name cap length", radius, cap, 1e-4f)
    }

    private fun assertInsideBone(segment: BodySegment, mesh: MannequinGeometry.Mesh, pose: SampledPose) {
        val joint = pose.joints.getValue(segment.joint)
        val world = MotionMath.mul(
            MotionMath.jointMatrix(joint.rotation, joint.position),
            MotionMath.segmentMatrix(segment.from, segment.to, segment.depthScale, 1f),
        )
        val from = joint.position + joint.rotation * segment.from
        val to = joint.position + joint.rotation * segment.to
        val bone = to - from
        val boneLen = bone.length().coerceAtLeast(1e-6f)
        val axis = bone * (1f / boneLen)
        val positions = mesh.positions
        var index = 0
        var maxDist = 0f
        while (index < positions.size) {
            val point = MotionMath.transformPoint(world, Vec3(positions[index], positions[index + 1], positions[index + 2]))
            val along = (point - from).dot(axis)
            val dist = distanceToSegment(point, from, to)
            if (dist > maxDist) maxDist = dist
            assertTrue(
                "${segment.joint} vertex along=$along bone=$boneLen radius=${segment.radius}",
                along > -segment.radius && along < boneLen + segment.radius,
            )
            index += 3
        }
        assertTrue(
            "${segment.joint} reaches ${maxDist} with radius ${segment.radius}",
            maxDist <= segment.radius + 1e-3f && maxDist > segment.radius * 0.85f,
        )
    }

    private fun distanceToSegment(point: Vec3, from: Vec3, to: Vec3): Float {
        val span = to - from
        val lengthSq = span.dot(span)
        if (lengthSq < 1e-12f) return (point - from).length()
        val t = ((point - from).dot(span) / lengthSq).coerceIn(0f, 1f)
        return (point - (from + span * t)).length()
    }

    private fun column(matrix: FloatArray, index: Int) = Vec3(
        matrix[index * 4],
        matrix[index * 4 + 1],
        matrix[index * 4 + 2],
    )

    private fun assertRightHanded(matrix: FloatArray) {
        val xAxis = column(matrix, 0)
        val yAxis = column(matrix, 1)
        val zAxis = column(matrix, 2)
        assertVec(zAxis, xAxis.cross(yAxis))
        assertEquals(1f, xAxis.length(), 1e-4f)
        assertEquals(1f, yAxis.length(), 1e-4f)
        assertEquals(1f, zAxis.length(), 1e-4f)
    }

    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(expected.x, actual.x, 1e-4f)
        assertEquals(expected.y, actual.y, 1e-4f)
        assertEquals(expected.z, actual.z, 1e-4f)
    }

    private fun context() = ApplicationProvider.getApplicationContext<Context>()
}
