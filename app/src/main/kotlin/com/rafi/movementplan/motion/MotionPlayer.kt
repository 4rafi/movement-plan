package com.rafi.movementplan.motion

import kotlinx.coroutines.flow.StateFlow

/**
 * On-device player. Filament renders the pose; the same state drives the
 * Option B controls (play, speed, phase cue, loop bar, camera).
 */
interface MotionPlayer {
    val state: StateFlow<MotionPlaybackState>
    fun load(exerciseId: String, file: MotionFile)
    fun play()
    fun pause()
    fun setSpeed(speed: Float)
    fun scrub(progress: Float)
    fun setCamera(preset: CameraPreset)
    fun resetCamera()
    fun orbitBy(deltaAzimuthDeg: Float, deltaElevationDeg: Float)
    fun setStyle(style: MannequinStyle)
    fun release()
}

data class MotionPlaybackState(
    val exerciseId: String = "",
    val isPlaying: Boolean = true,
    val speed: Float = 1f,
    val progress: Float = 0f,
    val currentTimeSec: Float = 0f,
    val durationSec: Float = 1f,
    val phaseCue: String = "",
    val breath: String = "breathe",
    val phaseKind: String = "move",
    val cameraPreset: CameraPreset = CameraPreset.ThreeQuarterFront,
)

data class MotionFile(val exerciseId: String, val json: String)

enum class CameraPreset { ThreeQuarterFront, Front, Side }

enum class MannequinStyle { Smooth }
