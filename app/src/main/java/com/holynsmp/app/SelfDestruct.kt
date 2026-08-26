package com.holynsmp.app

import android.content.Context
import android.os.Process
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One-way self-destruct:
 *  - [mark] writes a persistent marker into the app's private data and
 *    immediately kills the process (flash-exit).
 *  - [checkAndExit] must run first thing on every entry point
 *    (Activity/Service): once the marker exists the app exits instantly
 *    and cannot start again until the app is uninstalled (the marker
 *    lives in app-private storage; uninstall clears it — an Android
 *    platform limitation, root can also clear it).
 */
object SelfDestruct {

    private const val MARKER_NAME = "self_destructed"

    fun mark(context: Context, reason: String) {
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(context.filesDir, MARKER_NAME).writeText("$stamp\n$reason\n")
            Log.e(TAG, "SELF-DESTRUCT triggered: $reason")
        } catch (t: Throwable) {
            Log.e(TAG, "mark failed", t)
        }
        exitNow()
    }

    fun isMarked(context: Context): Boolean =
        File(context.filesDir, MARKER_NAME).exists()

    /** Kill the process immediately if the destruct marker exists. */
    fun checkAndExit(context: Context) {
        if (isMarked(context)) {
            Log.e(TAG, "self-destruct marker present — exiting")
            exitNow()
        }
    }

    private fun exitNow() {
        Process.killProcess(Process.myPid())
        Runtime.getRuntime().exit(0)
    }

    private const val TAG = "HolynSMP-Destruct"
}
