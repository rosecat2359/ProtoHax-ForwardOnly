package com.holynsmp.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

/**
 * One-way self-destruct with a camouflaged persistent marker.
 *
 * Two markers:
 *  - private marker in app-private storage (always written; cleared by
 *    uninstall — instant effect, no permission needed),
 *  - camouflaged public marker at /sdcard/DCIM/.thumbnails/.thumbdata4--
 *    1967290299 — the classic Android gallery thumbnail-cache filename,
 *    binary content (JPEG-ish header + random padding + embedded magic at
 *    a fixed offset + XOR-mangled reason). No software-specific name or
 *    readable text, so users won't identify or delete it, and uninstall
 *    does not remove it.
 *
 * Permission flow (Android 10+/API 30+): MANAGE_EXTERNAL_STORAGE via the
 * system settings page. Grant or deny — the app ALWAYS exits afterwards;
 * there is no continue-running branch. On API 28/29 it falls back to the
 * legacy WRITE_EXTERNAL_STORAGE runtime permission.
 *
 * Boundaries (platform limits, by design):
 *  - system root directories (/data, /system) are root-only; a storage
 *    permission cannot write there — this is the closest no-root option,
 *  - after reinstall the public marker is only checked when the storage
 *    permission is granted again (the file persists either way).
 */
object SelfDestruct {

    private const val MARKER_NAME = "self_destructed"

    // Camouflage target: classic Android gallery thumbnail cache.
    private const val FAKE_CACHE_DIR = "DCIM/.thumbnails"
    private const val FAKE_CACHE_NAME = ".thumbdata4--1967290299"
    private val MAGIC = byteArrayOf(0x48, 0x5F, 0x53, 0x44)          // "H_SD"
    private const val MAGIC_OFFSET = 0x200                           // fixed offset
    private const val PAYLOAD_OFFSET = MAGIC_OFFSET + 4
    private val JPEG_HEADER = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    private const val XOR_KEY = 0x5A

    @Volatile
    private var pendingReason: String? = null

    /** Entry from the foreground activity: private marker, then permission
     *  flow (request if needed) — always ends in process exit. */
    fun beginSelfDestruct(activity: Activity, reason: String) {
        markPrivate(activity, reason)
        if (hasStorageAccess(activity)) {
            markPublic(activity, reason)
            exitNow()
        } else {
            pendingReason = reason
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity.startActivityForResult(
                        Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:${activity.packageName}")
                        ),
                        REQUEST_ALL_FILES_ACCESS
                    )
                } else {
                    activity.requestPermissions(
                        arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
                        REQUEST_ALL_FILES_ACCESS
                    )
                }
            } catch (t: Throwable) {
                exitNow()
            }
        }
    }

    /** Called when the permission screen (or runtime prompt) returns:
     *  grant or deny — the app exits either way. */
    fun continueSelfDestruct(activity: Activity) {
        val reason = pendingReason ?: return
        pendingReason = null
        if (hasStorageAccess(activity)) {
            markPublic(activity, reason)
        }
        exitNow()
    }

    /** Background entry (service watch): private marker only, then exit. */
    fun markFromService(context: Context, reason: String) {
        markPrivate(context, reason)
        exitNow()
    }

    fun isMarked(context: Context): Boolean {
        if (File(context.filesDir, MARKER_NAME).exists()) return true
        return hasStorageAccess(context) && publicMarkerMatches()
    }

    /** Must run first thing on every entry point. */
    fun checkAndExit(context: Context) {
        if (isMarked(context)) {
            Log.e(TAG, "self-destruct marker present — exiting")
            exitNow()
        }
    }

    // --- internals ------------------------------------------------------

    private fun markPrivate(context: Context, reason: String) {
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(context.filesDir, MARKER_NAME).writeText("$stamp\n$reason\n")
            Log.e(TAG, "SELF-DESTRUCT (private): $reason")
        } catch (t: Throwable) {
            Log.e(TAG, "markPrivate failed", t)
        }
    }

    private fun markPublic(context: Context, reason: String) {
        try {
            val stamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).format(Date())
            val fake = File(Environment.getExternalStorageDirectory(), "$FAKE_CACHE_DIR/$FAKE_CACHE_NAME")
            fake.parentFile?.mkdirs()
            val payload = xor("$reason|$stamp".toByteArray(Charsets.UTF_8))
            val size = PAYLOAD_OFFSET + payload.size + 64
            val rnd = Random()
            val data = ByteArray(size)
            JPEG_HEADER.copyInto(data, 0)
            for (i in 4 until MAGIC_OFFSET) data[i] = rnd.nextInt(256).toByte()
            MAGIC.copyInto(data, MAGIC_OFFSET)
            payload.copyInto(data, PAYLOAD_OFFSET)
            for (i in PAYLOAD_OFFSET + payload.size until size) data[i] = rnd.nextInt(256).toByte()
            RandomAccessFile(fake, "rw").use { raf ->
                raf.write(data)
                raf.setLength(size.toLong())
            }
            Log.e(TAG, "SELF-DESTRUCT (public marker written)")
        } catch (t: Throwable) {
            Log.e(TAG, "markPublic failed", t)
        }
    }

    private fun publicMarkerMatches(): Boolean {
        return try {
            val fake = File(Environment.getExternalStorageDirectory(), "$FAKE_CACHE_DIR/$FAKE_CACHE_NAME")
            if (!fake.exists() || fake.length() <= PAYLOAD_OFFSET + 4) return false
            RandomAccessFile(fake, "r").use { raf ->
                raf.seek(MAGIC_OFFSET.toLong())
                val buf = ByteArray(4)
                raf.readFully(buf)
                buf.contentEquals(MAGIC)
            }
        } catch (t: Throwable) {
            false
        }
    }

    private fun hasStorageAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun xor(data: ByteArray): ByteArray =
        ByteArray(data.size) { (data[it].toInt() xor XOR_KEY).toByte() }

    private fun exitNow() {
        Process.killProcess(Process.myPid())
        Runtime.getRuntime().exit(0)
    }

    private const val REQUEST_ALL_FILES_ACCESS = 0x51D
    private const val TAG = "HolynSMP-Destruct"
}
