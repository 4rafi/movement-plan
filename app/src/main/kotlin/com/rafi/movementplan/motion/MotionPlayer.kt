package com.rafi.movementplan.motion

/**
 * Base-independent player API. Filament and the motion files arrive in v2.2.
 * v2.0.0 keeps the interface so the Train screen can grow into it without a rewrite.
 */
interface MotionPlayer {
    fun load(exerciseId: String, file: MotionFile)
    fun play()
    fun pause()
    fun scrub(progress: Float)
    fun setCamera(preset: CameraPreset)
    fun setStyle(style: MannequinStyle)
}

data class MotionFile(val exerciseId: String, val json: String)

enum class CameraPreset { ThreeQuarterFront, Front, Side }

enum class MannequinStyle { Smooth }
