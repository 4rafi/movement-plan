package com.rafi.movementplan.motion

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Seed pack lives in assets and is copied to `files/motions`. Reads prefer the
 * copy. [ensureInstalled] compares the installed `pack.json` version with the
 * bundled one, so an upgrade (v2.2.1's `1.0.0` pack to v2.3.0's `1.1.0`) replaces
 * `files/motions` instead of keeping the old clips just because the folder exists.
 */
class MotionLibrary(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "motions")

    fun ensureInstalled() {
        val assetPack = readAsset("pack.json")
        val assetVersion = JSONObject(assetPack).optString("version")
        val installed = File(root, "pack.json")
        val installedVersion = if (installed.exists()) {
            runCatching { JSONObject(installed.readText()).optString("version") }.getOrDefault("")
        } else {
            ""
        }
        if (assetVersion != installedVersion || !File(root, "skeletons/mp-neutral-v1.json").exists()) {
            root.deleteRecursively()
            copyTree("motions", root)
        }
    }

    fun pack(): MotionPack {
        ensureInstalled()
        return MotionJson.parsePack(text("pack.json"))
    }

    fun skeleton(): SkeletonFile {
        ensureInstalled()
        val pack = MotionJson.parsePack(text("pack.json"))
        return MotionJson.parseSkeleton(text(pack.skeletonFile))
    }

    fun motionFile(exerciseId: String): MotionFile {
        ensureInstalled()
        val relative = "$exerciseId.motion.json"
        return MotionFile(exerciseId, text(relative))
    }

    fun has(exerciseId: String): Boolean {
        ensureInstalled()
        return File(root, "$exerciseId.motion.json").exists()
    }

    fun text(relative: String): String {
        val copied = File(root, relative)
        if (copied.exists()) return copied.readText()
        return readAsset(relative)
    }

    private fun readAsset(relative: String): String =
        app.assets.open("motions/$relative").bufferedReader().use { it.readText() }

    private fun copyTree(assetPath: String, dest: File) {
        val children = app.assets.list(assetPath)
        if (children == null || children.isEmpty()) {
            val opened = runCatching { app.assets.open(assetPath) }.getOrNull() ?: return
            dest.parentFile?.mkdirs()
            opened.use { input -> dest.outputStream().use { input.copyTo(it) } }
            return
        }
        dest.mkdirs()
        children.forEach { child -> copyTree("$assetPath/$child", File(dest, child)) }
    }
}
