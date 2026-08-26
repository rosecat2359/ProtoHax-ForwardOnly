package com.holynsmp.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Release integrity checks:
 *  - signature verification (rejects repackaged APKs — a repack must be
 *    re-signed, and any other key fails the comparison),
 *  - SHA-256 of the native core for the device ABI (the .so is a prebuilt
 *    artifact, so its hash is stable across builds and independent of the
 *    dex; classes.dex is intentionally NOT self-hashed — its hash depends
 *    on these very constants, which would make the check self-referential).
 *
 * EXPECTED_* values must be refreshed whenever libgojni.so is rebuilt.
 * Helper: hash each lib/<abi>/libgojni.so from the release APK
 * (sha256sum output, lowercase hex).
 */
object IntegrityCheck {

    // CN=Bencat2359, O=rosecat2359 personal signing certificate (SHA-256).
    private const val EXPECTED_SIGNER_SHA256 =
        "27a5828f2f13838157d0c9266ce502573f6ccccdc736ecf7779737382557e1a0"

    private val EXPECTED_CORE_SHA256 = mapOf(
        "arm64-v8a" to "72bae9c4528501560df75f0223d3104fd282fa71d29c98faf93c099e20b42538",
        "armeabi-v7a" to "4e8bb2556b22e707905234396c9e496d19eaee29ea2e8a1a1e77502aba105232",
        "x86" to "8df4b16fa1ad8e432a6bc163c7a0391d1df88e89681d0b5234f1aae93d64a7f5",
        "x86_64" to "79f6b0cc8c8c946a7c157b6af04b238a4e7a4783a0fa3c633a31fbab827f2908"
    )

    /** Returns true when the APK passes signature and core-hash checks. */
    fun verifyAll(context: Context): Boolean {
        val sigOk = verifySignature(context)
        val coreOk = verifyCoreHashes(context)
        val ok = sigOk && coreOk
        if (!ok) {
            Log.e(TAG, "integrity check failed: signature=$sigOk core=$coreOk")
        }
        return ok
    }

    private fun verifySignature(context: Context): Boolean {
        return try {
            val info = context.packageManager.getPackageInfo(
                context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signer = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return false
            val digest = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())
            digest.toHex() == EXPECTED_SIGNER_SHA256
        } catch (t: Throwable) {
            Log.e(TAG, "signature check error", t)
            false
        }
    }

    private fun verifyCoreHashes(context: Context): Boolean {
        return try {
            val apkPath = context.applicationInfo.sourceDir
            val abi = Build.SUPPORTED_ABIS.firstOrNull { EXPECTED_CORE_SHA256.containsKey(it) }
                ?: return false
            val expected = EXPECTED_CORE_SHA256[abi] ?: return false
            hashEntry(apkPath, "lib/$abi/libgojni.so") == expected
        } catch (t: Throwable) {
            Log.e(TAG, "core hash check error", t)
            false
        }
    }

    private fun hashEntry(apkPath: String, entry: String): String? {
        return try {
            ZipFile(apkPath).use { zip ->
                val ze = zip.getEntry(entry) ?: return null
                zip.getInputStream(ze).use { input ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        digest.update(buf, 0, n)
                    }
                    digest.digest().toHex()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "hash entry error: $entry", t)
            null
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private const val TAG = "HolynSMP-Integrity"
}
