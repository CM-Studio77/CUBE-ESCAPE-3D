package com.example.game.math

import com.example.game.model.FaceId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Gimbal-lock-free quaternion 3D rotation engine for continuous, smooth manipulation
 * of the 6-faced cube in Jetpack Compose.
 *
 * Features:
 * - Screen-space virtual trackball rotation around the axis perpendicular to finger drag
 *   (eliminating Euler-angle gimbal lock and diagonal axis bias).
 * - Frame-rate-independent inertial momentum with smooth exponential angular damping.
 * - Cubic ease-out Spherical Linear Interpolation (SLERP) for face-focus and 180° flips.
 */
class CubeRotationEngine(
    initialOrientation: Quat = DEFAULT_HERO_ORIENTATION
) {
    var orientation: Quat = initialOrientation.normalized()
        private set

    var isDragging: Boolean = false
        private set

    private var angularAxis: Vec3 = Vec3.UNIT_Y
    private var angularSpeedRadPerSec: Float = 0f

    private var slerpStart: Quat? = null
    private var slerpTarget: Quat? = null
    private var slerpElapsedSec: Float = 0f
    private var slerpDurationSec: Float = 0.36f

    val isAnimatingTransition: Boolean
        get() = slerpStart != null && slerpTarget != null

    fun beginDrag() {
        isDragging = true
        cancelTransition()
        angularSpeedRadPerSec = 0f
    }

    /**
     * Applies a continuous screen-space pointer drag delta `(dx, dy)` using an exact
     * axis-angle quaternion around the axis perpendicular to the drag direction.
     */
    fun applyDragDelta(
        dx: Float,
        dy: Float,
        viewportMinPx: Float,
        zoom: Float = 1f,
        dtSeconds: Float = 1f / 60f
    ) {
        val distance = hypot(dx, dy)
        if (distance < 1e-4f) return

        // Drag right (+dx) rotates around +Y; drag down (+dy) rotates around +X.
        // Combining them into a single axis Vec3(dy, dx, 0) gives true isotropic trackball rotation.
        val axis = Vec3(dy, dx, 0f).normalized()
        val sensitivity = (2.85f / viewportMinPx.coerceAtLeast(320f)) / zoom.coerceAtLeast(0.8f)
        val angleRad = distance * sensitivity

        val deltaQuat = Quat.fromAxisAngle(axis, angleRad)
        orientation = (deltaQuat * orientation).normalized()

        val safeDt = dtSeconds.coerceIn(0.004f, 0.05f)
        val instantSpeed = (angleRad / safeDt).coerceAtMost(MAX_ANGULAR_SPEED_RAD_PER_SEC)
        angularAxis = axis
        // Blend instantaneous velocity for silky flick release without jitter
        angularSpeedRadPerSec = angularSpeedRadPerSec * 0.35f + instantSpeed * 0.65f
    }

    fun endDrag() {
        isDragging = false
    }

    fun animateTo(target: Quat, durationSec: Float = 0.36f) {
        angularSpeedRadPerSec = 0f
        slerpStart = orientation
        slerpTarget = target.normalized()
        slerpElapsedSec = 0f
        slerpDurationSec = durationSec.coerceAtLeast(0.05f)
    }

    fun focusOnFace(face: FaceId, durationSec: Float = 0.36f) {
        animateTo(Quat.focusOnFace(face), durationSec)
    }

    fun flip180(durationSec: Float = 0.38f) {
        val flipped = (Quat.fromAxisAngle(Vec3.UNIT_Y, PI.toFloat()) * orientation).normalized()
        animateTo(flipped, durationSec)
    }

    fun resetToHero(durationSec: Float = 0.36f) {
        animateTo(DEFAULT_HERO_ORIENTATION, durationSec)
    }

    fun cancelTransition() {
        slerpStart = null
        slerpTarget = null
        slerpElapsedSec = 0f
    }

    /**
     * Advances SLERP transitions or free-spinning angular momentum by [dtSeconds].
     * Returns the updated unit quaternion orientation.
     */
    fun stepFrame(
        dtSeconds: Float,
        allowMomentum: Boolean = true
    ): Quat {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val start = slerpStart
        val target = slerpTarget

        if (start != null && target != null && !isDragging) {
            slerpElapsedSec += dt
            val rawT = (slerpElapsedSec / slerpDurationSec).coerceIn(0f, 1f)
            val easedT = 1f - (1f - rawT).pow(3) // Cubic ease-out
            orientation = Quat.slerp(start, target, easedT)
            if (rawT >= 1f) {
                orientation = target
                cancelTransition()
            }
            return orientation
        }

        if (!isDragging && allowMomentum && abs(angularSpeedRadPerSec) > MIN_ANGULAR_SPEED_RAD_PER_SEC) {
            val stepAngle = angularSpeedRadPerSec * dt
            val deltaQuat = Quat.fromAxisAngle(angularAxis, stepAngle)
            orientation = (deltaQuat * orientation).normalized()

            // Smooth frame-rate-independent exponential damping (~0.90 per 60Hz frame)
            angularSpeedRadPerSec *= 0.90f.pow(dt * 60f)
            if (abs(angularSpeedRadPerSec) <= MIN_ANGULAR_SPEED_RAD_PER_SEC) {
                angularSpeedRadPerSec = 0f
            }
        }

        return orientation
    }

    /**
     * Smooth turntable spin used for preview and victory celebration modes.
     */
    fun stepIdleTurntable(
        dtSeconds: Float,
        elapsedSeconds: Float,
        yawRadPerSec: Float = 0.44f,
        pitchWaveRadPerSec: Float = 0.14f,
        pitchWaveFreq: Float = 0.75f
    ): Quat {
        if (isDragging) return orientation
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val qSpin = Quat.fromAxisAngle(Vec3.UNIT_Y, dt * yawRadPerSec) *
            Quat.fromAxisAngle(Vec3.UNIT_X, sin(elapsedSeconds * pitchWaveFreq) * dt * pitchWaveRadPerSec)
        orientation = (qSpin * orientation).normalized()
        return orientation
    }

    /** Rotates a face normal into current camera/world space. */
    fun worldNormal(face: FaceId): Vec3 = orientation.rotate(face.normal)

    /** Returns true when [face] faces toward the camera (+Z). */
    fun isFaceFrontFacing(face: FaceId): Boolean = worldNormal(face).z > 0f

    /** Orders all 6 cube faces back-to-front by their rotated normal Z depth. */
    fun sortedFacesBackToFront(): List<FaceId> =
        FaceId.entries.sortedBy { worldNormal(it).z }

    companion object {
        // Classic architectural three-quarter isometric angle showing Top, Front-Left, Front-Right
        val DEFAULT_HERO_ORIENTATION: Quat = (
            Quat.fromAxisAngle(Vec3.UNIT_X, 0.52f) *
                Quat.fromAxisAngle(Vec3.UNIT_Y, -0.78f)
            ).normalized()

        private const val MAX_ANGULAR_SPEED_RAD_PER_SEC = 14f
        private const val MIN_ANGULAR_SPEED_RAD_PER_SEC = 0.008f
    }
}
