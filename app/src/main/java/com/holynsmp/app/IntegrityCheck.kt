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
        "arm64-v8a" to "7560eb60a463b6b8e37ae2e0db0a640f5ed3ad5f7f2aecab7b6783d050fc67d7",
        "armeabi-v7a" to "cae90c0404e72e3d8abc9a852fb09a492f4df7a7b3378143ead2d398b66f8868",
        "x86" to "918d9269a4ce682a30def59a4ae2641f2cd3c53cba0876ea5cd8b1ea3d9e9a7b",
        "x86_64" to "f091ab5c989c4fb629e38c3c66d06f6a636a9ccae296b73c053b13edcf7e288c"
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
