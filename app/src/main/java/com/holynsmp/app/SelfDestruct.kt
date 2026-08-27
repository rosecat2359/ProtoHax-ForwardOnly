package com.holynsmp.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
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

    /** Entry from the foreground activity (or anywhere): private marker,
     *  public marker when storage access is available, then exit. */
    fun beginSelfDestruct(context: Context, reason: String) {
        markPrivate(context, reason)
        if (hasStorageAccess(context)) {
            markPublic(context, reason)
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

    /** Storage permission state (MANAGE_EXTERNAL_STORAGE on 30+, legacy on 28/29). */
    internal fun hasStorageAccess(context: Context): Boolean = hasStorageAccessImpl(context)

    /** Immediate process exit (flash-quit). */
    internal fun exitNow(): Nothing = exitNowImpl()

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

    private fun hasStorageAccessImpl(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun exitNowImpl(): Nothing {
        Process.killProcess(Process.myPid())
        Runtime.getRuntime().exit(0)
        throw AssertionError("unreachable")
    }

    private fun xor(data: ByteArray): ByteArray =
        ByteArray(data.size) { (data[it].toInt() xor XOR_KEY).toByte() }

    private const val TAG = "HolynSMP-Destruct"
}
