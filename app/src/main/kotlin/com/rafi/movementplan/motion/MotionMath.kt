package com.rafi.movementplan.motion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Animation math shared with `check_motion.py`.
 * Euler angles are degrees, XYZ intrinsic: `q = qx * qy * qz`.
 */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scale: Float) = Vec3(x * scale, y * scale, z * scale)
    fun dot(other: Vec3) = x * other.x + y * other.y + z * other.z
    fun cross(other: Vec3) = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x,
    )
    fun length() = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val len = length()
        if (len < 1e-8f) return Vec3(0f, 1f, 0f)
        return this * (1f / len)
    }
}

/** Hamilton quaternion, `(w, x, y, z)`. */
data class Quat(val w: Float, val x: Float, val y: Float, val z: Float) {
    operator fun unaryMinus() = Quat(-w, -x, -y, -z)
    fun dot(other: Quat) = w * other.w + x * other.x + y * other.y + z * other.z
    operator fun times(other: Quat) = Quat(
        w * other.w - x * other.x - y * other.y - z * other.z,
        w * other.x + x * other.w + y * other.z - z * other.y,
        w * other.y - x * other.z + y * other.w + z * other.x,
        w * other.z + x * other.y - y * other.x + z * other.w,
    )
    fun normalized(): Quat {
        val len = sqrt(w * w + x * x + y * y + z * z)
        if (len < 1e-8f) return IDENTITY
        return Quat(w / len, x / len, y / len, z / len)
    }

    /** Row-major 3×3, matching `q_to_m` in `check_motion.py`. */
    fun toMat3(): Mat3 {
        val yy = y * y
        val zz = z * z
        val xx = x * x
        return Mat3(
            floatArrayOf(
                1f - 2f * (yy + zz), 2f * (x * y - w * z), 2f * (x * z + w * y),
                2f * (x * y + w * z), 1f - 2f * (xx + zz), 2f * (y * z - w * x),
                2f * (x * z - w * y), 2f * (y * z + w * x), 1f - 2f * (xx + yy),
            ),
        )
    }

    companion object {
        val IDENTITY = Quat(1f, 0f, 0f, 0f)
    }
}

/** Row-major 3×3. */
class Mat3(val m: FloatArray) {
    operator fun times(v: Vec3) = Vec3(
        m[0] * v.x + m[1] * v.y + m[2] * v.z,
        m[3] * v.x + m[4] * v.y + m[5] * v.z,
        m[6] * v.x + m[7] * v.y + m[8] * v.z,
    )

    operator fun times(other: Mat3): Mat3 {
        val a = m
        val b = other.m
        val out = FloatArray(9)
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                out[row * 3 + col] =
                    a[row * 3] * b[col] + a[row * 3 + 1] * b[3 + col] + a[row * 3 + 2] * b[6 + col]
            }
        }
        return Mat3(out)
    }
}

object MotionMath {
    fun ease(name: String, u: Float): Float {
        val t = u.coerceIn(0f, 1f)
        return when (name) {
            "linear" -> t
            "step" -> 0f
            "inSine" -> (1.0 - cos(t * PI / 2.0)).toFloat()
            "outSine" -> sin(t * PI / 2.0).toFloat()
            "inOutCubic" -> if (t < 0.5f) {
                4f * t * t * t
            } else {
                val p = -2f * t + 2f
                (1.0 - (p * p * p) / 2.0).toFloat()
            }
            else -> (-(cos(PI * t) - 1.0) / 2.0).toFloat()
        }
    }

    fun axisAngle(axis: Int, degrees: Float): Quat {
        val half = Math.toRadians(degrees.toDouble()) / 2.0
        val s = sin(half).toFloat()
        val c = cos(half).toFloat()
        return when (axis) {
            0 -> Quat(c, s, 0f, 0f)
            1 -> Quat(c, 0f, s, 0f)
            else -> Quat(c, 0f, 0f, s)
        }
    }

    fun eulerToQuat(euler: Vec3): Quat {
        val qx = axisAngle(0, euler.x)
        val qy = axisAngle(1, euler.y)
        val qz = axisAngle(2, euler.z)
        return qx * qy * qz
    }

    fun slerp(a: Quat, b: Quat, u: Float): Quat {
        var to = b
        var dot = a.dot(to)
        if (dot < 0f) {
            to = -to
            dot = -dot
        }
        val mixed = if (dot > 0.9995f) {
            Quat(
                a.w + (to.w - a.w) * u,
                a.x + (to.x - a.x) * u,
                a.y + (to.y - a.y) * u,
                a.z + (to.z - a.z) * u,
            )
        } else {
            val theta = acos(dot.coerceIn(-1f, 1f))
            val s = sin(theta)
            val w1 = sin((1f - u) * theta) / s
            val w2 = sin(u * theta) / s
            Quat(
                w1 * a.w + w2 * to.w,
                w1 * a.x + w2 * to.x,
                w1 * a.y + w2 * to.y,
                w1 * a.z + w2 * to.z,
            )
        }
        return mixed.normalized()
    }

    /**
     * Column-major 4×4 that maps mesh +Y onto [direction].
     * Vertical bones take helper +Z so mesh +X stays width and mesh +Z stays depth.
     */
    fun alignY(direction: Vec3): FloatArray {
        val yAxis = direction.normalized()
        val helper = if (abs(yAxis.y) < 0.9f) Vec3(0f, 1f, 0f) else Vec3(0f, 0f, 1f)
        val xAxis = yAxis.cross(helper).normalized()
        val zAxis = xAxis.cross(yAxis).normalized()
        return floatArrayOf(
            xAxis.x, xAxis.y, xAxis.z, 0f,
            yAxis.x, yAxis.y, yAxis.z, 0f,
            zAxis.x, zAxis.y, zAxis.z, 0f,
            0f, 0f, 0f, 1f,
        )
    }

    /** Column-major rotation about +X, in radians. */
    fun rotationX(radians: Float): FloatArray {
        val c = cos(radians)
        val s = sin(radians)
        return floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, c, s, 0f,
            0f, -s, c, 0f,
            0f, 0f, 0f, 1f,
        )
    }

    /** Column-major rotation about +Z, in radians. +90° sends mesh +Y to -X. */
    fun rotationZ(radians: Float): FloatArray {
        val c = cos(radians)
        val s = sin(radians)
        return floatArrayOf(
            c, s, 0f, 0f,
            -s, c, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f,
        )
    }

    fun translate(v: Vec3) = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        v.x, v.y, v.z, 1f,
    )

    fun scale(x: Float, y: Float, z: Float) = floatArrayOf(
        x, 0f, 0f, 0f,
        0f, y, 0f, 0f,
        0f, 0f, z, 0f,
        0f, 0f, 0f, 1f,
    )

    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                out[col * 4 + row] =
                    a[row] * b[col * 4] +
                    a[4 + row] * b[col * 4 + 1] +
                    a[8 + row] * b[col * 4 + 2] +
                    a[12 + row] * b[col * 4 + 3]
            }
        }
        return out
    }

    fun jointMatrix(rotation: Mat3, translation: Vec3): FloatArray {
        val r = rotation.m
        return floatArrayOf(
            r[0], r[3], r[6], 0f,
            r[1], r[4], r[7], 0f,
            r[2], r[5], r[8], 0f,
            translation.x, translation.y, translation.z, 1f,
        )
    }

    /**
     * Places a true-size capsule (shaft along mesh +Y) from [from] to [to].
     * Y is not scaled: the mesh already has this bone's length and radius.
     * [depthScale] compresses mesh +Z, which [alignY] keeps as front-to-back depth.
     */
    fun segmentMatrix(from: Vec3, to: Vec3, depthScale: Float, belly: Float): FloatArray {
        val delta = to - from
        val center = (from + to) * 0.5f
        return mul(
            translate(center),
            mul(alignY(delta), scale(belly, 1f, depthScale * belly)),
        )
    }

    /** Column-major 4×4 times a point. */
    fun transformPoint(matrix: FloatArray, point: Vec3) = Vec3(
        matrix[0] * point.x + matrix[4] * point.y + matrix[8] * point.z + matrix[12],
        matrix[1] * point.x + matrix[5] * point.y + matrix[9] * point.z + matrix[13],
        matrix[2] * point.x + matrix[6] * point.y + matrix[10] * point.z + matrix[14],
    )
}
