package com.example.game.math

import com.example.game.model.FaceId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 0f)
    }

    fun lerp(target: Vec3, t: Float): Vec3 = Vec3(
        x + (target.x - x) * t,
        y + (target.y - y) * t,
        z + (target.z - z) * t
    )

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UNIT_X = Vec3(1f, 0f, 0f)
        val UNIT_Y = Vec3(0f, 1f, 0f)
        val UNIT_Z = Vec3(0f, 0f, 1f)
    }
}

/**
 * Unit quaternion for smooth, gimbal-lock-free 3D cube trackball rotation.
 */
data class Quat(val w: Float, val x: Float, val y: Float, val z: Float) {
    operator fun times(o: Quat): Quat = Quat(
        w = w * o.w - x * o.x - y * o.y - z * o.z,
        x = w * o.x + x * o.w + y * o.z - z * o.y,
        y = w * o.y - x * o.z + y * o.w + z * o.x,
        z = w * o.z + x * o.y - y * o.x + z * o.w
    )

    fun conjugate(): Quat = Quat(w, -x, -y, -z)

    fun normalized(): Quat {
        val len = sqrt(w * w + x * x + y * y + z * z)
        return if (len > 1e-6f) Quat(w / len, x / len, y / len, z / len) else IDENTITY
    }

    fun rotate(v: Vec3): Vec3 {
        // Fast q * (0, v) * q^-1 using vector form: v + 2 * qv x (qv x v + w * v)
        val qv = Vec3(x, y, z)
        val t = qv.cross(v) * 2f
        return v + (t * w) + qv.cross(t)
    }

    companion object {
        val IDENTITY = Quat(1f, 0f, 0f, 0f)

        // Hero isometric three-quarter viewing angle showing FRONT, TOP, and RIGHT faces
        val HERO_VIEW: Quat = (
            fromAxisAngle(Vec3.UNIT_X, 0.44f) *
                fromAxisAngle(Vec3.UNIT_Y, -0.58f)
            ).normalized()

        fun fromAxisAngle(axis: Vec3, radians: Float): Quat {
            val n = axis.normalized()
            val half = radians * 0.5f
            val s = sin(half)
            return Quat(cos(half), n.x * s, n.y * s, n.z * s)
        }

        fun slerp(a: Quat, b: Quat, t: Float): Quat {
            val qa = a.normalized()
            var qb = b.normalized()
            var dot = qa.w * qb.w + qa.x * qb.x + qa.y * qb.y + qa.z * qb.z
            if (dot < 0f) {
                qb = Quat(-qb.w, -qb.x, -qb.y, -qb.z)
                dot = -dot
            }
            if (dot > 0.9995f) {
                return Quat(
                    qa.w + (qb.w - qa.w) * t,
                    qa.x + (qb.x - qa.x) * t,
                    qa.y + (qb.y - qa.y) * t,
                    qa.z + (qb.z - qa.z) * t
                ).normalized()
            }
            val theta0 = acos(dot.coerceIn(-1f, 1f))
            val theta = theta0 * t
            val sinTheta0 = sin(theta0)
            val s0 = cos(theta) - dot * sin(theta) / sinTheta0
            val s1 = sin(theta) / sinTheta0
            return Quat(
                s0 * qa.w + s1 * qb.w,
                s0 * qa.x + s1 * qb.x,
                s0 * qa.y + s1 * qb.y,
                s0 * qa.z + s1 * qb.z
            ).normalized()
        }

        /**
         * Returns a pleasant angled orientation showcasing the requested face clearly in front
         * while retaining subtle 3D depth so adjacent edges remain visible.
         */
        fun focusOnFace(face: FaceId): Quat {
            val base = when (face) {
                FaceId.FRONT -> IDENTITY
                FaceId.BACK -> fromAxisAngle(Vec3.UNIT_Y, Math.PI.toFloat())
                FaceId.RIGHT -> fromAxisAngle(Vec3.UNIT_Y, -Math.PI.toFloat() / 2f)
                FaceId.LEFT -> fromAxisAngle(Vec3.UNIT_Y, Math.PI.toFloat() / 2f)
                FaceId.TOP -> fromAxisAngle(Vec3.UNIT_X, Math.PI.toFloat() / 2f)
                FaceId.BOTTOM -> fromAxisAngle(Vec3.UNIT_X, -Math.PI.toFloat() / 2f)
            }
            val tilt = fromAxisAngle(Vec3.UNIT_X, 0.24f) * fromAxisAngle(Vec3.UNIT_Y, -0.26f)
            return (tilt * base).normalized()
        }
    }
}

data class CubeRayHit(
    val face: FaceId,
    val localPoint: Vec3,
    val s: Float, // [-1, 1] along face.uAxis
    val t: Float  // [-1, 1] along face.vAxis
)

/**
 * Exact slab ray intersection against the unit cube [-1, 1]^3 in cube-local space.
 */
fun intersectRayUnitCube(origin: Vec3, dir: Vec3): CubeRayHit? {
    var tMin = Float.NEGATIVE_INFINITY
    var tMax = Float.POSITIVE_INFINITY

    fun slab(o: Float, d: Float): Boolean {
        if (abs(d) < 1e-6f) {
            return o in -1f..1f
        }
        var t1 = (-1f - o) / d
        var t2 = (1f - o) / d
        if (t1 > t2) {
            val tmp = t1
            t1 = t2
            t2 = tmp
        }
        if (t1 > tMin) tMin = t1
        if (t2 < tMax) tMax = t2
        return tMin <= tMax
    }

    if (!slab(origin.x, dir.x)) return null
    if (!slab(origin.y, dir.y)) return null
    if (!slab(origin.z, dir.z)) return null

    val hitDist = if (tMin >= 0f) tMin else tMax
    if (hitDist < 0f) return null

    val hit = origin + dir * hitDist
    val ax = abs(hit.x)
    val ay = abs(hit.y)
    val az = abs(hit.z)

    val face = when {
        ax >= ay && ax >= az -> if (hit.x > 0f) FaceId.RIGHT else FaceId.LEFT
        ay >= ax && ay >= az -> if (hit.y > 0f) FaceId.TOP else FaceId.BOTTOM
        else -> if (hit.z > 0f) FaceId.FRONT else FaceId.BACK
    }

    val s = hit.dot(face.uAxis).coerceIn(-1f, 1f)
    val t = hit.dot(face.vAxis).coerceIn(-1f, 1f)
    return CubeRayHit(face = face, localPoint = hit, s = s, t = t)
}
