package com.rafi.movementplan.motion

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural mannequin meshes. Normals face outward.
 * Capsules are built at their real radius and cylinder length. Scaling one of
 * them on Y stretches the round caps into spikes, so the player must not.
 * Sphere, box, cylinder, disc, and quad stay unit-sized.
 */
object MannequinGeometry {
    class Mesh(
        val positions: FloatArray,
        val normals: FloatArray,
        val indices: IntArray,
    )

    fun sphere(latBands: Int = 12, lonBands: Int = 16): Mesh = rings(
        lonBands,
        List(latBands + 1) { lat ->
            val theta = Math.PI * lat / latBands
            val y = cos(theta).toFloat()
            val radius = sin(theta).toFloat()
            Ring(y, radius, y, radius)
        },
    )

    /**
     * Cylinder shaft length for a bone of [segmentLength]. The shaft is a little
     * shorter than the bone so the hemispherical caps overlap the joint without
     * sticking out by more than [radius].
     */
    fun capsuleCylinderLength(segmentLength: Float, radius: Float): Float =
        max(0.001f, segmentLength - radius * 0.4f)

    /**
     * Capsule along +Y, already at world size: shaft length [cylLen], round caps
     * of [radius]. Do not scale Y afterwards.
     */
    fun capsule(radius: Float = 1f, cylLen: Float = 1f, segments: Int = 16, capRings: Int = 8): Mesh {
        val half = cylLen * 0.5f
        val rings = ArrayList<Ring>()
        for (i in 0..capRings) {
            val phi = -Math.PI / 2.0 + (Math.PI / 2.0) * i / capRings
            val sy = sin(phi).toFloat()
            val sr = cos(phi).toFloat()
            rings += Ring(-half + sy * radius, sr * radius, sy, sr)
        }
        rings += Ring(half, radius, 0f, 1f)
        for (i in 1..capRings) {
            val phi = (Math.PI / 2.0) * i / capRings
            val sy = sin(phi).toFloat()
            val sr = cos(phi).toFloat()
            rings += Ring(half + sy * radius, sr * radius, sy, sr)
        }
        return rings(segments, rings.asReversed())
    }

    /** Unit cylinder, y in [-0.5, 0.5], radius 1, with flat ends. Scaling Y by a length does not stretch a cap. */
    fun cylinder(segments: Int = 16): Mesh {
        val side = rings(segments, listOf(Ring(0.5f, 1f, 0f, 1f), Ring(-0.5f, 1f, 0f, 1f)))
        val positions = side.positions.toMutableList()
        val normals = side.normals.toMutableList()
        val indices = side.indices.toMutableList()
        fun add(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
            val index = positions.size / 3
            positions += x; positions += y; positions += z
            normals += nx; normals += ny; normals += nz
            return index
        }
        val bottom = add(0f, -0.5f, 0f, 0f, -1f, 0f)
        val top = add(0f, 0.5f, 0f, 0f, 1f, 0f)
        val bottomRing = IntArray(segments) { s ->
            val theta = 2.0 * Math.PI * s / segments
            add(cos(theta).toFloat(), -0.5f, sin(theta).toFloat(), 0f, -1f, 0f)
        }
        val topRing = IntArray(segments) { s ->
            val theta = 2.0 * Math.PI * s / segments
            add(cos(theta).toFloat(), 0.5f, sin(theta).toFloat(), 0f, 1f, 0f)
        }
        for (s in 0 until segments) {
            val next = (s + 1) % segments
            indices += bottom
            indices += bottomRing[s]
            indices += bottomRing[next]
            indices += top
            indices += topRing[next]
            indices += topRing[s]
        }
        return Mesh(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    fun box(): Mesh {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        fun face(normal: Vec3, a: Vec3, b: Vec3, c: Vec3, d: Vec3) {
            val start = positions.size / 3
            listOf(a, b, c, d).forEach { p ->
                positions += p.x; positions += p.y; positions += p.z
                normals += normal.x; normals += normal.y; normals += normal.z
            }
            indices += start; indices += start + 1; indices += start + 2
            indices += start; indices += start + 2; indices += start + 3
        }
        val h = 0.5f
        face(Vec3(0f, 1f, 0f), Vec3(-h, h, -h), Vec3(-h, h, h), Vec3(h, h, h), Vec3(h, h, -h))
        face(Vec3(0f, -1f, 0f), Vec3(-h, -h, h), Vec3(-h, -h, -h), Vec3(h, -h, -h), Vec3(h, -h, h))
        face(Vec3(0f, 0f, 1f), Vec3(-h, -h, h), Vec3(h, -h, h), Vec3(h, h, h), Vec3(-h, h, h))
        face(Vec3(0f, 0f, -1f), Vec3(h, -h, -h), Vec3(-h, -h, -h), Vec3(-h, h, -h), Vec3(h, h, -h))
        face(Vec3(1f, 0f, 0f), Vec3(h, -h, h), Vec3(h, -h, -h), Vec3(h, h, -h), Vec3(h, h, h))
        face(Vec3(-1f, 0f, 0f), Vec3(-h, -h, -h), Vec3(-h, -h, h), Vec3(-h, h, h), Vec3(-h, h, -h))
        return Mesh(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    fun disc(segments: Int = 32): Mesh {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        positions += 0f; positions += 0f; positions += 0f
        normals += 0f; normals += 1f; normals += 0f
        for (s in 0 until segments) {
            val theta = 2.0 * Math.PI * s / segments
            positions += cos(theta).toFloat(); positions += 0f; positions += sin(theta).toFloat()
            normals += 0f; normals += 1f; normals += 0f
        }
        for (s in 0 until segments) {
            val next = if (s + 1 == segments) 1 else s + 2
            indices += 0; indices += next; indices += s + 1
        }
        return Mesh(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    fun quad(): Mesh {
        val h = 0.5f
        val positions = floatArrayOf(
            -h, 0f, -h, h, 0f, -h, h, 0f, h, -h, 0f, h,
        )
        val normals = floatArrayOf(
            0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f,
        )
        return Mesh(positions, normals, intArrayOf(0, 2, 1, 0, 3, 2))
    }

    /** Positive when triangle faces point the same way as the vertex normals. */
    fun outwardScore(mesh: Mesh): Int {
        var good = 0
        var bad = 0
        val p = mesh.positions
        val n = mesh.normals
        for (t in mesh.indices.indices step 3) {
            val i0 = mesh.indices[t]
            val i1 = mesh.indices[t + 1]
            val i2 = mesh.indices[t + 2]
            val ax = p[i1 * 3] - p[i0 * 3]
            val ay = p[i1 * 3 + 1] - p[i0 * 3 + 1]
            val az = p[i1 * 3 + 2] - p[i0 * 3 + 2]
            val bx = p[i2 * 3] - p[i0 * 3]
            val by = p[i2 * 3 + 1] - p[i0 * 3 + 1]
            val bz = p[i2 * 3 + 2] - p[i0 * 3 + 2]
            val cx = ay * bz - az * by
            val cy = az * bx - ax * bz
            val cz = ax * by - ay * bx
            val len = sqrt(cx * cx + cy * cy + cz * cz)
            if (len < 1e-6f) continue
            val nx = (n[i0 * 3] + n[i1 * 3] + n[i2 * 3]) / 3f
            val ny = (n[i0 * 3 + 1] + n[i1 * 3 + 1] + n[i2 * 3 + 1]) / 3f
            val nz = (n[i0 * 3 + 2] + n[i1 * 3 + 2] + n[i2 * 3 + 2]) / 3f
            if (cx * nx + cy * ny + cz * nz >= 0f) good++ else bad++
        }
        return good - bad
    }

    private class Ring(val y: Float, val radius: Float, val ny: Float, val nr: Float)

    private fun rings(segments: Int, rings: List<Ring>): Mesh {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val ids = Array(rings.size) { IntArray(segments) }
        rings.forEachIndexed { ringIndex, ring ->
            for (s in 0 until segments) {
                val theta = 2.0 * Math.PI * s / segments
                val c = cos(theta).toFloat()
                val si = sin(theta).toFloat()
                ids[ringIndex][s] = positions.size / 3
                positions += c * ring.radius
                positions += ring.y
                positions += si * ring.radius
                val nx = c * ring.nr
                val ny = ring.ny
                val nz = si * ring.nr
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-8f)
                normals += nx / len
                normals += ny / len
                normals += nz / len
            }
        }
        for (ringIndex in 0 until rings.lastIndex) {
            val lower = ids[ringIndex]
            val upper = ids[ringIndex + 1]
            for (s in 0 until segments) {
                val next = (s + 1) % segments
                indices += lower[s]
                indices += lower[next]
                indices += upper[s]
                indices += lower[next]
                indices += upper[next]
                indices += upper[s]
            }
        }
        return Mesh(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }
}
