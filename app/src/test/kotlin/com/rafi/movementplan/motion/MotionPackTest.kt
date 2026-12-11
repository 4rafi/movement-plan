package com.rafi.movementplan.motion

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MotionPackTest {
    @Test
    fun packSkeletonAndAllElevenMotionsParse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = MotionLibrary(context)
        val pack = library.pack()
        assertEquals("1.0.0", pack.version)
        assertEquals(11, pack.motionIds.size)
        val skeleton = library.skeleton()
        assertEquals("mp-neutral-v1", skeleton.id)
        assertEquals("1.0.0", skeleton.version)
        assertEquals(17, skeleton.joints.size)
        assertEquals(Vec3(0f, 0.95f, 0f), skeleton.rootRestPosition)
        skeleton.joints.forEachIndexed { index, joint ->
            if (joint.parent != null) {
                val parent = skeleton.joints.indexOfFirst { it.name == joint.parent }
                assertTrue("${joint.name} is listed before its parent", parent in 0 until index)
            }
        }
        val head = skeleton.joints.first { it.name == "head" }
        assertEquals(listOf(0.165f, 0.165f, 0.158f), listOf(head.radii!!.x, head.radii.y, head.radii.z))
        pack.motionIds.forEach { id ->
            val clip = MotionJson.parseClip(library.motionFile(id).json)
            assertEquals(id, clip.id)
            assertEquals("seated_core", clip.category)
            assertEquals(skeleton.id, clip.skeleton)
            assertTrue(clip.duration > 0f)
            assertTrue(clip.phases.isNotEmpty())
            assertTrue(clip.working.isNotEmpty())
        }
        val copied = library.text("seated-knee-lift.motion.json")
        assertTrue(copied.contains("\"id\": \"seated-knee-lift\""))
        assertTrue(File(context.filesDir, "motions/seated-knee-lift.motion.json").exists())
        assertTrue(File(context.filesDir, "motions/skeletons/mp-neutral-v1.json").exists())
    }

    @Test
    fun everySeatedCoreExerciseHasAMotionFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seed = context.assets.open("plan_seed.json").bufferedReader().use { it.readText() }
        val items = JSONObject(seed).getJSONArray("items")
        val library = MotionLibrary(context)
        val ids = mutableListOf<String>()
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            if (item.optString("category") != "seated_core" || item.isNull("exerciseId")) continue
            val exerciseId = item.getString("exerciseId")
            if (exerciseId.isBlank()) continue
            ids += exerciseId
            assertTrue(library.has(exerciseId))
            assertEquals(exerciseId, MotionJson.parseClip(library.motionFile(exerciseId).json).id)
        }
        assertEquals(11, ids.distinct().size)
    }

    @Test
    fun easingAndSlerpMatchTheReference() {
        assertEquals(0.25f, MotionMath.ease("linear", 0.25f), 1e-6f)
        assertEquals(0f, MotionMath.ease("step", 0.9f), 0f)
        assertEquals(0.2928932f, MotionMath.ease("inSine", 0.5f), 1e-5f)
        assertEquals(0.70710678f, MotionMath.ease("outSine", 0.5f), 1e-5f)
        assertEquals(0.5f, MotionMath.ease("inOutSine", 0.5f), 1e-6f)
        assertEquals(0.0625f, MotionMath.ease("inOutCubic", 0.25f), 1e-5f)
        assertEquals(0.9375f, MotionMath.ease("inOutCubic", 0.75f), 1e-5f)
        val identity = MotionMath.eulerToQuat(Vec3(0f, 0f, 0f))
        val quarter = MotionMath.eulerToQuat(Vec3(90f, 0f, 0f))
        assertClose(Quat(0.70710678f, 0.70710678f, 0f, 0f), quarter)
        assertClose(Quat(0.92387953f, 0.38268343f, 0f, 0f), MotionMath.slerp(identity, quarter, 0.5f))
    }

    @Test
    fun kneeLiftSamplesMatchCheckMotionAtQuarterPoints() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clip = MotionJson.parseClip(MotionLibrary(context).motionFile("seated-knee-lift").json)
        assertEquals(14f, clip.duration, 0f)
        assertClose(Quat(0.70613772f, -0.70613772f, 0.03700711f, 0.03700711f), MotionSampler.sampleQuat(clip.tracks.getValue("hip_l"), 0f))
        assertClose(Quat(0.61481773f, -0.78693081f, 0.04124130f, 0.03222123f), MotionSampler.sampleQuat(clip.tracks.getValue("hip_l"), 0.5f))
        assertClose(Quat(0.51433223f, -0.85599258f, 0.04486067f, 0.02695501f), MotionSampler.sampleQuat(clip.tracks.getValue("hip_l"), clip.duration / 4f))
        assertClose(Quat(0.70613772f, -0.70613772f, 0.03700711f, 0.03700711f), MotionSampler.sampleQuat(clip.tracks.getValue("hip_l"), clip.duration / 2f))
        val root = MotionSampler.sampleVec(clip.rootKeys, clip.duration / 2f, Vec3(0f, 0.95f, 0f))
        assertEquals(0f, root.x, 1e-5f)
        assertEquals(0.52f, root.y, 1e-5f)
        assertEquals(0f, root.z, 1e-5f)
    }

    @Test
    fun phaseCueChangesOnTheBoundaryAndBellyPulses() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = MotionLibrary(context)
        val knee = MotionJson.parseClip(library.motionFile("seated-knee-lift").json)
        assertEquals("Lift left knee toward chest", MotionSampler.phase(knee, 0f).cue)
        assertEquals("exhale", MotionSampler.phase(knee, 0f).breath)
        assertEquals("move", MotionSampler.phase(knee, 0f).kind)
        val quarter = MotionSampler.phase(knee, knee.duration / 4f)
        assertEquals("Hold 5 s, keep breathing", quarter.cue)
        assertEquals("breathe", quarter.breath)
        assertEquals("holdPosition", quarter.kind)
        val half = MotionSampler.phase(knee, knee.duration / 2f)
        assertEquals("Lift right knee toward chest", half.cue)
        assertEquals("exhale", half.breath)
        assertEquals("Lower slowly, inhale", MotionSampler.phase(knee, knee.duration).cue)
        val brace = MotionJson.parseClip(library.motionFile("abdominal-bracing").json)
        assertTrue(brace.bellyPulse)
        assertEquals(1f, MotionSampler.bellyScale(brace, 0f), 1e-5f)
        assertEquals(1.045f, MotionSampler.bellyScale(brace, brace.duration / 8f), 1e-4f)
        assertEquals(1f, MotionSampler.bellyScale(knee, knee.duration / 8f), 0f)
    }

    @Test
    fun onlyOneCardStaysOpen() {
        assertEquals("core-march", ActiveViewport.toggle(null, "core-march"))
        assertEquals("core-knee", ActiveViewport.toggle("core-march", "core-knee"))
        assertEquals(null, ActiveViewport.toggle("core-knee", "core-knee"))
        assertEquals("core-march", ActiveViewport.initialOpen(true, listOf("core-march", "core-knee")))
        assertEquals(null, ActiveViewport.initialOpen(false, listOf("res-row")))
        assertEquals(null, ActiveViewport.initialOpen(true, emptyList()))
    }

    @Test
    fun playbackClockLoopsAndHonoursHalfSpeed() {
        val clock = PlaybackClock()
        clock.advance(3f, duration = 10f, loop = true)
        assertEquals(3f, clock.timeSec, 1e-5f)
        clock.chooseSpeed(0.5f)
        clock.advance(4f, duration = 10f, loop = true)
        assertEquals(5f, clock.timeSec, 1e-5f)
        clock.chooseSpeed(1f)
        clock.advance(8f, duration = 10f, loop = true)
        assertEquals(3f, clock.timeSec, 1e-5f)
        val paused = PlaybackClock()
        paused.playing = false
        paused.advance(5f, 10f, loop = true)
        assertEquals(0f, paused.timeSec, 0f)
        paused.scrub(0.25f, 8f)
        assertEquals(2f, paused.timeSec, 0f)
    }

    @Test
    fun meshesFaceOutward() {
        listOf(
            "sphere" to MannequinGeometry.sphere(),
            "capsule" to MannequinGeometry.capsule(),
            "box" to MannequinGeometry.box(),
            "cylinder" to MannequinGeometry.cylinder(),
            "disc" to MannequinGeometry.disc(),
            "quad" to MannequinGeometry.quad(),
        ).forEach { (name, mesh) ->
            val score = MannequinGeometry.outwardScore(mesh)
            assertTrue("$name score $score", score > 0)
            mesh.indices.forEach { index -> assertTrue(index in 0 until mesh.positions.size / 3) }
        }
    }

    private fun assertClose(expected: Quat, actual: Quat) {
        val same = abs(expected.w - actual.w) + abs(expected.x - actual.x) +
            abs(expected.y - actual.y) + abs(expected.z - actual.z)
        val flipped = abs(expected.w + actual.w) + abs(expected.x + actual.x) +
            abs(expected.y + actual.y) + abs(expected.z + actual.z)
        assertTrue("expected $expected actual $actual", minOf(same, flipped) < 1e-4f)
    }
}
