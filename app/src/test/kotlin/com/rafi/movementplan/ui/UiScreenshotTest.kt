package com.rafi.movementplan.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.rafi.movementplan.data.db.SettingsEntity
import com.rafi.movementplan.ui.theme.Cream
import com.rafi.movementplan.ui.theme.DaylightTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
/**
 * Compose screenshots from Robolectric, not a phone. They show the streak
 * flames and the Settings backup rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "w411dp-h900dp-xhdpi")
    fun todayShowsAFlameOnEachRing() {
        compose.setContent {
            DaylightTheme {
                Box(Modifier.fillMaxSize().background(Cream)) {
                TodayScreen(
                    model = TodayModel(
                        eyebrow = "Tuesday, 1 Dec",
                        doneCount = 2,
                        rings = listOf(
                            ring(RingKey.Log, "Log", "72.4 kg logged", null, true, 1, Accent.Teal),
                            ring(RingKey.Fast, "Fast", "Fasted today", null, true, 5, Accent.Amber),
                            ring(RingKey.Train, "Train", "Upper body · 20 min", "Start", false, 0, Accent.Teal),
                            ring(RingKey.Walk, "Walk", "40 / 90 min this week", "Add walk", false, 1, Accent.Teal),
                        ),
                        upNextTitle = "Upper body",
                        upNextDetail = "Week 3 · 1–2 sets · 20 min",
                        bodyLine = "172 cm · 72.4 kg · BMI 24.5",
                    ),
                    onGear = {},
                    onRing = {},
                    onPlay = {},
                )
                }
            }
        }
        write("today-streaks.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test
    fun settingsShowsBackupRowsAndTheRamp() {
        compose.setContent {
            DaylightTheme {
                SettingsScreen(
                    settings = SettingsEntity(
                        heightCm = 172.0,
                        goalWeightKg = 68.0,
                        weeklyWalkTargetMin = 90,
                        autoStepUp = true,
                        setupComplete = true,
                    ),
                    error = null,
                    backupLabel = "Last backup: 5 Dec 2026, 16:50",
                    onBack = {},
                    onUnits = {},
                    onHeight = {},
                    onGoal = {},
                    onTarget = {},
                    onAuto = {},
                    onBackup = {},
                    onRestore = {},
                )
            }
        }
        write("settings-backup.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }

    private fun ring(
        key: RingKey,
        title: String,
        status: String,
        action: String?,
        done: Boolean,
        streak: Int,
        accent: Accent,
    ) = RingModel(key, title, status, action, done, if (done) 1f else 0.4f, streak, accent)

    private fun write(name: String, bitmap: Bitmap) {
        val file = File(screenshotDir(), name)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun screenshotDir(): File {
        var dir = File("src/test/kotlin/com/rafi/movementplan/ui/UiScreenshotTest.kt").absoluteFile
        if (!dir.exists()) dir = File("app/src/test/kotlin/com/rafi/movementplan/ui/UiScreenshotTest.kt").absoluteFile
        repeat(12) {
            if (File(dir, "settings.gradle.kts").exists()) return File(dir, "docs/screenshots/v2.1")
            dir = dir.parentFile ?: return File("docs/screenshots/v2.1")
        }
        return File("docs/screenshots/v2.1")
    }
}
