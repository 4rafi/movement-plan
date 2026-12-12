package com.rafi.movementplan.motion

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MotionPackTest {
    private val CLIP_CATEGORIES = setOf("seated_core", "resistance", "digestion", "walk")

    @Test
    fun packSkeletonAndAllThirtyThreeMotionsParse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = MotionLibrary(context)
        val pack = library.pack()
        val packJson = JSONObject(library.text("pack.json"))
        assertEquals("1.1.0", pack.version)
        assertEquals("full-plan-v2.3", packJson.getString("packId"))
        assertEquals(33, pack.motionIds.size)
        assertHashes(context, packJson.getJSONArray("skeletons"))
        assertHashes(context, packJson.getJSONArray("motions"))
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
        val categories = mutableSetOf<String>()
        pack.motionIds.forEach { id ->
            val clip = MotionJson.parseClip(library.motionFile(id).json)
            assertEquals(id, clip.id)
            assertTrue(clip.category in CLIP_CATEGORIES)
            categories += clip.category
            assertEquals(skeleton.id, clip.skeleton)
            assertTrue(clip.duration > 0f)
            assertTrue(clip.phases.isNotEmpty())
            assertTrue(clip.working.isNotEmpty())
            listOf("front", "side", "threeQuarter").forEach { preset ->
                assertTrue(clip.cameraPresets.getValue(preset).margin >= 0.15f)
            }
        }
        assertEquals(CLIP_CATEGORIES, categories)
        val copied = library.text("seated-knee-lift.motion.json")
        assertTrue(copied.contains("\"id\": \"seated-knee-lift\""))
        assertTrue(File(context.filesDir, "motions/seated-knee-lift.motion.json").exists())
        assertTrue(File(context.filesDir, "motions/skeletons/mp-neutral-v1.json").exists())
        assertEquals("side", MotionJson.parseClip(library.motionFile("wall-pushup").json).cameraDefault)
    }

    @Test
    fun everyPlannedExerciseHasOneMatchingClip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seed = context.assets.open("plan_seed.json").bufferedReader().use { it.readText() }
        val items = JSONObject(seed).getJSONArray("items")
        val library = MotionLibrary(context)
        val byCategory = linkedMapOf<String, MutableList<String>>()
        CLIP_CATEGORIES.forEach { byCategory[it] = mutableListOf() }
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            val category = item.optString("category")
            if (category !in CLIP_CATEGORIES || item.isNull("exerciseId")) continue
            val exerciseId = item.getString("exerciseId")
            if (exerciseId.isBlank()) continue
            byCategory.getValue(category) += exerciseId
            assertTrue(library.has(exerciseId))
            val clip = MotionJson.parseClip(library.motionFile(exerciseId).json)
            assertEquals(exerciseId, clip.id)
            assertEquals(category, clip.category)
        }
        assertEquals(11, byCategory.getValue("seated_core").distinct().size)
        assertEquals(11, byCategory.getValue("resistance").distinct().size)
        assertEquals(8, byCategory.getValue("digestion").distinct().size)
        assertEquals(3, byCategory.getValue("walk").distinct().size)
        val planned = byCategory.values.flatten().toSet()
        assertEquals(planned, library.pack().motionIds.toSet())
    }

    @Test
    fun libraryRefreshesInstalledPackWhenVersionChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.filesDir, "motions")
        File(root, "skeletons").mkdirs()
        File(root, "pack.json").writeText("""{"format":"mp-motion-pack","version":"1.0.0","motions":[]}""")
        File(root, "skeletons/mp-neutral-v1.json").writeText("{}")
        File(root, "stale-v1.motion.json").writeText("{}")
        val library = MotionLibrary(context)
        val pack = library.pack()
        assertEquals("1.1.0", pack.version)
        assertEquals(33, pack.motionIds.size)
        assertFalse(File(root, "stale-v1.motion.json").exists())
        assertTrue(File(root, "wall-pushup.motion.json").exists())
        val knee = MotionJson.parseClip(library.motionFile("seated-knee-lift").json)
        assertEquals(0.15f, knee.cameraPresets.getValue("threeQuarter").margin, 0f)
        File(root, "marker.txt").writeText("keep")
        assertEquals("1.1.0", library.pack().version)
        assertTrue(File(root, "marker.txt").exists())
    }

    @Test
    fun propFieldsParseAndBandAnchorsResolve() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = MotionLibrary(context)
        val wall = MotionJson.parseClip(library.motionFile("wall-pushup").json).props.single()
        assertEquals("wall", wall.type)
        assertEquals(Vec3(1.4f, 2f, 0.08f), wall.size)
        assertEquals(0.36f, wall.position.z, 0f)
        val bridge = MotionJson.parseClip(library.motionFile("glute-bridge").json).props
        assertEquals(listOf("bed", "pillow"), bridge.map { it.type })
        assertEquals(1, MotionProps.staticPieces(bridge[1]).size)
        val child = MotionJson.parseClip(library.motionFile("childs-pose").json).props.first { it.type == "pillow" }
        val pillows = MotionProps.staticPieces(child)
        assertEquals(2, pillows.size)
        assertEquals(PropMesh.SPHERE, pillows[0].mesh)
        assertEquals(0.06f, pillows[0].center.y, 1e-4f)
        assertEquals(0.18f, pillows[1].center.y, 1e-4f)
        assertEquals(0.24f, pillows[0].scale.x, 1e-4f)
        val bands = MotionJson.parseClip(library.motionFile("band-row").json).props.filter { it.type == "band" }
        assertEquals(listOf("wrist_l", "ankle_l"), bands[0].anchors)
        assertEquals(listOf("wrist_r", "ankle_r"), bands[1].anchors)
        val press = MotionJson.parseClip(library.motionFile("chest-press").json).props.filter { it.type == "band" }
        assertEquals("world:0.19,0.72,-0.25", press[0].anchors[1])
        val joints = mapOf("wrist_l" to Vec3(0.2f, 1f, 0.1f))
        assertEquals(Vec3(0.2f, 1f, 0.1f), MotionProps.resolveAnchor("wrist_l", joints))
        assertEquals(Vec3(0.19f, 0.72f, -0.25f), MotionProps.resolveAnchor("world:0.19,0.72,-0.25", emptyMap()))
        assertEquals(null, MotionProps.resolveAnchor("world:nope", emptyMap()))
        val span = MotionProps.bandSpan(Vec3(0f, 0f, 0f), Vec3(0f, 3f, 4f))
        assertEquals(Vec3(0f, 1.5f, 2f), span.midpoint)
        assertEquals(5f, span.length, 1e-5f)
        assertEquals(0.6f, span.direction.y, 1e-5f)
        assertEquals(0.8f, span.direction.z, 1e-5f)
        assertEquals(0.01f, MotionProps.bandSpan(Vec3(0f, 0f, 0f), Vec3(0.001f, 0f, 0f)).length, 0f)
        val bells = MotionJson.parseClip(library.motionFile("overhead-press").json).props.filter { it.type == "dumbbell" }
        assertEquals(listOf("wrist_l"), bells[0].anchors)
        assertEquals(listOf("wrist_r"), bells[1].anchors)
        val pieces = MotionProps.dumbbellPieces()
        assertEquals(listOf(0f, -0.075f, 0.075f), pieces.map { it.center.x })
        assertTrue(pieces.all { it.center.y == -0.09f && it.rotZ > 1f })
        val walk = MotionJson.parseClip(library.motionFile("walk-warmup").json).props.single()
        assertEquals("treadmill", walk.type)
        assertEquals(2.8f, walk.beltSpeedKmh, 1e-4f)
        assertEquals(7, MotionProps.staticPieces(walk).size)
        val probe = MotionJson.parseClip(
            """
            {
              "format": "mp-motion",
              "id": "prop-probe",
              "name": "Probe",
              "category": "resistance",
              "skeleton": "mp-neutral-v1",
              "duration": 1,
              "tracks": {},
              "working": ["hip_l"],
              "phases": [{"start": 0, "end": 1, "kind": "move", "breath": "breathe", "cue": "Go"}],
              "props": [
                {"type": "wall", "unused": true},
                {"type": "bed", "mystery": "ok"},
                {"type": "treadmill", "beltSpeedKmh": 4.2, "note": "ignored"}
              ]
            }
            """.trimIndent(),
        )
        assertEquals(MotionProps.WALL_SIZE, probe.props[0].size)
        assertEquals(MotionProps.BED_SIZE, probe.props[1].size)
        assertEquals(4.2f, probe.props[2].beltSpeedKmh, 1e-4f)
        val framed = MotionFraming.clipBounds(library.skeleton(), MotionJson.parseClip(library.motionFile("wall-pushup").json))
        assertTrue(framed.max.y >= 1.9f)
        assertTrue(framed.min.y <= 0f)
        val upright = MotionMath.transformPoint(MotionMath.rotationZ((Math.PI / 2.0).toFloat()), Vec3(0f, 1f, 0f))
        assertEquals(-1f, upright.x, 1e-4f)
        assertEquals(0f, upright.y, 1e-4f)
        val rail = MotionMath.transformPoint(MotionMath.rotationX((Math.PI / 2.0).toFloat()), Vec3(0f, 1f, 0f))
        assertEquals(1f, rail.z, 1e-4f)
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
        assertEquals("core-march", ActiveViewport.initialOpen(listOf("core-march", "core-knee")))
        assertEquals("res-row", ActiveViewport.initialOpen(listOf("res-row")))
        assertEquals(null, ActiveViewport.initialOpen(emptyList()))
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

    private fun assertHashes(context: Context, rows: org.json.JSONArray) {
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val relative = row.getString("file")
            val bytes = context.assets.open("motions/$relative").use { it.readBytes() }
            assertEquals(relative, row.getString("sha256"), sha256(bytes))
            if (row.has("bytes")) assertEquals(relative, row.getInt("bytes"), bytes.size)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun assertClose(expected: Quat, actual: Quat) {
        val same = abs(expected.w - actual.w) + abs(expected.x - actual.x) +
            abs(expected.y - actual.y) + abs(expected.z - actual.z)
        val flipped = abs(expected.w + actual.w) + abs(expected.x + actual.x) +
            abs(expected.y + actual.y) + abs(expected.z + actual.z)
        assertTrue("expected $expected actual $actual", minOf(same, flipped) < 1e-4f)
    }
}
