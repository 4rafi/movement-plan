package com.rafi.movementplan.motion

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PropMesh { BOX, CYLINDER, SPHERE }

enum class PropShade { WOOD, WALL, BED, MATTRESS, PILLOW, BELT, BAND, IRON }

/**
 * One mesh in a prop's local frame. [scale] is applied to the unit mesh:
 * a box's scale is its full size, a cylinder's scale is `(radius, length, radius)`,
 * and a sphere's scale is half the ellipsoid size because the unit sphere has radius 1
 * (the same result as `THREE.SphereGeometry(0.5)` scaled by the full size).
 */
data class PropPiece(
    val mesh: PropMesh,
    val center: Vec3,
    val scale: Vec3,
    val rotX: Float = 0f,
    val rotZ: Float = 0f,
    val shade: PropShade,
)

/** Midpoint, clamped length, and unit direction of a resistance band. */
data class BandSpan(val midpoint: Vec3, val length: Float, val direction: Vec3)

/**
 * Layout for the six minimal props. Rendering and the framing box share this
 * so a wall, bed, pillow, or treadmill that the camera fits is the one drawn.
 */
object MotionProps {
    const val BAND_RADIUS = 0.012f
    private const val PILLOW_STACK = 0.16f
    private val RIGHT_ANGLE = (Math.PI / 2.0).toFloat()

    val WALL_SIZE = Vec3(1.4f, 2f, 0.08f)
    val BED_SIZE = Vec3(1.1f, 0.42f, 2f)

    fun resolvedSize(prop: MotionProp): Vec3 {
        if (prop.size.x != 0f || prop.size.y != 0f || prop.size.z != 0f) return prop.size
        return when (prop.type) {
            "wall" -> WALL_SIZE
            "bed" -> BED_SIZE
            else -> prop.size
        }
    }

    fun staticPieces(prop: MotionProp): List<PropPiece> = when (prop.type) {
        "wall" -> listOf(wall(resolvedSize(prop)))
        "bed" -> bed(resolvedSize(prop))
        "pillow" -> pillows(resolvedSize(prop))
        "treadmill" -> treadmill()
        else -> emptyList()
    }

    fun dumbbellPieces(): List<PropPiece> {
        val iron = PropShade.IRON
        val bar = PropPiece(
            mesh = PropMesh.CYLINDER,
            center = Vec3(0f, -0.09f, 0f),
            scale = Vec3(0.014f, 0.18f, 0.014f),
            rotZ = RIGHT_ANGLE,
            shade = iron,
        )
        val disc = { x: Float ->
            PropPiece(
                mesh = PropMesh.CYLINDER,
                center = Vec3(x, -0.09f, 0f),
                scale = Vec3(0.042f, 0.036f, 0.042f),
                rotZ = RIGHT_ANGLE,
                shade = iron,
            )
        }
        return listOf(bar, disc(-0.075f), disc(0.075f))
    }

    /** `"world:x,y,z"` or a joint name looked up in [joints]. Unknown anchors are null. */
    fun parseWorld(anchor: String): Vec3? {
        if (!anchor.startsWith("world:")) return null
        val parts = anchor.removePrefix("world:").split(",")
        if (parts.size != 3) return null
        val x = parts[0].trim().toFloatOrNull() ?: return null
        val y = parts[1].trim().toFloatOrNull() ?: return null
        val z = parts[2].trim().toFloatOrNull() ?: return null
        return Vec3(x, y, z)
    }

    fun resolveAnchor(anchor: String, joints: Map<String, Vec3>): Vec3? {
        parseWorld(anchor)?.let { return it }
        if (anchor.startsWith("world:")) return null
        return joints[anchor]
    }

    fun bandSpan(start: Vec3, end: Vec3): BandSpan {
        val delta = end - start
        val raw = delta.length()
        val direction = if (raw < 1e-8f) Vec3(0f, 1f, 0f) else delta * (1f / raw)
        return BandSpan((start + end) * 0.5f, max(0.01f, raw), direction)
    }

    fun localMatrix(piece: PropPiece): FloatArray {
        var matrix = MotionMath.scale(piece.scale.x, piece.scale.y, piece.scale.z)
        if (piece.rotZ != 0f) matrix = MotionMath.mul(MotionMath.rotationZ(piece.rotZ), matrix)
        if (piece.rotX != 0f) matrix = MotionMath.mul(MotionMath.rotationX(piece.rotX), matrix)
        return MotionMath.mul(MotionMath.translate(piece.center), matrix)
    }

    /** World AABB of a static prop, or null for props that follow the body. */
    fun staticBounds(prop: MotionProp): Aabb? {
        val pieces = staticPieces(prop)
        if (pieces.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        pieces.forEach { piece ->
            localCorners(piece).forEach { local ->
                val world = rotateY(local, prop.rotY) + prop.position
                minX = min(minX, world.x)
                minY = min(minY, world.y)
                minZ = min(minZ, world.z)
                maxX = max(maxX, world.x)
                maxY = max(maxY, world.y)
                maxZ = max(maxZ, world.z)
            }
        }
        return Aabb(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ))
    }

    private fun wall(size: Vec3) = PropPiece(
        mesh = PropMesh.BOX,
        center = Vec3(0f, size.y / 2f, 0f),
        scale = size,
        shade = PropShade.WALL,
    )

    private fun bed(size: Vec3): List<PropPiece> {
        val baseH = 0.65f * size.y
        val topH = 0.35f * size.y
        return listOf(
            PropPiece(
                mesh = PropMesh.BOX,
                center = Vec3(0f, baseH / 2f, 0f),
                scale = Vec3(size.x, baseH, size.z),
                shade = PropShade.BED,
            ),
            PropPiece(
                mesh = PropMesh.BOX,
                center = Vec3(0f, baseH + topH / 2f, 0f),
                scale = Vec3(size.x + 0.02f, topH, size.z + 0.02f),
                shade = PropShade.MATTRESS,
            ),
        )
    }

    private fun pillows(size: Vec3): List<PropPiece> {
        if (size.y <= PILLOW_STACK) {
            return listOf(pillow(size.x, size.y, size.z, size.y / 2f))
        }
        val layer = size.y / 2f
        return (0..1).map { index -> pillow(size.x, layer, size.z, layer * (index + 0.5f)) }
    }

    private fun pillow(width: Float, height: Float, depth: Float, centerY: Float) = PropPiece(
        mesh = PropMesh.SPHERE,
        center = Vec3(0f, centerY, 0f),
        scale = Vec3(width / 2f, height / 2f, depth / 2f),
        shade = PropShade.PILLOW,
    )

    private fun treadmill(): List<PropPiece> {
        val wood = PropShade.WOOD
        return listOf(
            PropPiece(PropMesh.BOX, Vec3(0f, 0.06f, 0f), Vec3(0.74f, 0.12f, 1.55f), shade = wood),
            PropPiece(PropMesh.BOX, Vec3(0f, 0.128f, -0.02f), Vec3(0.56f, 0.025f, 1.44f), shade = PropShade.BELT),
            PropPiece(PropMesh.CYLINDER, Vec3(0.34f, 0.62f, 0.66f), Vec3(0.023f, 1.05f, 0.023f), shade = wood),
            PropPiece(PropMesh.CYLINDER, Vec3(-0.34f, 0.62f, 0.66f), Vec3(0.023f, 1.05f, 0.023f), shade = wood),
            PropPiece(PropMesh.CYLINDER, Vec3(0.34f, 0.94f, 0.38f), Vec3(0.018f, 0.58f, 0.018f), rotX = RIGHT_ANGLE, shade = wood),
            PropPiece(PropMesh.CYLINDER, Vec3(-0.34f, 0.94f, 0.38f), Vec3(0.018f, 0.58f, 0.018f), rotX = RIGHT_ANGLE, shade = wood),
            PropPiece(PropMesh.BOX, Vec3(0f, 1.12f, 0.64f), Vec3(0.68f, 0.14f, 0.18f), rotX = -0.35f, shade = wood),
        )
    }

    private fun localCorners(piece: PropPiece): List<Vec3> {
        val half = when (piece.mesh) {
            PropMesh.BOX -> piece.scale * 0.5f
            PropMesh.CYLINDER -> Vec3(piece.scale.x, piece.scale.y * 0.5f, piece.scale.z)
            PropMesh.SPHERE -> piece.scale
        }
        val out = ArrayList<Vec3>(8)
        for (sx in intArrayOf(-1, 1)) {
            for (sy in intArrayOf(-1, 1)) {
                for (sz in intArrayOf(-1, 1)) {
                    val offset = Vec3(half.x * sx, half.y * sy, half.z * sz)
                    out += piece.center + rotatePiece(offset, piece.rotX, piece.rotZ)
                }
            }
        }
        return out
    }

    private fun rotatePiece(v: Vec3, rotX: Float, rotZ: Float): Vec3 {
        val spun = if (rotZ == 0f) v else rotateZ(v, rotZ)
        return if (rotX == 0f) spun else rotateX(spun, rotX)
    }

    private fun rotateX(v: Vec3, radians: Float): Vec3 {
        val c = cos(radians)
        val s = sin(radians)
        return Vec3(v.x, c * v.y - s * v.z, s * v.y + c * v.z)
    }

    private fun rotateZ(v: Vec3, radians: Float): Vec3 {
        val c = cos(radians)
        val s = sin(radians)
        return Vec3(c * v.x - s * v.y, s * v.x + c * v.y, v.z)
    }

    private fun rotateY(v: Vec3, degrees: Float): Vec3 {
        if (degrees == 0f) return v
        val rad = Math.toRadians(degrees.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Vec3(c * v.x + s * v.z, v.y, -s * v.x + c * v.z)
    }
}
