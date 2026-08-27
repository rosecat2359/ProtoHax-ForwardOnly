package com.holynsmp.app

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.util.Log

/**
 * Detects on-device packet-capture environments (the ones a phone can
 * actually sense): an external VPN (sniffer VPNs hijack VpnService),
 * a global HTTP proxy, or known sniffer apps being installed.
 *
 * Passive sniffing on routers/gateways/PCs is undetectable from the
 * phone — that is out of scope by nature.
 */
object SnifferGuard {

    /** Known on-device capture tools; add as needed. */
    private val SNIFFER_PACKAGES = listOf(
        "com.emanuelef.remote_capture", // PCAPdroid
        "com.guoshi.httpcanary",        // HttpCanary
        "app.greyshirts.sslcapture",    // Packet Capture
        "com.nexes.manager"             // tcpdump manager
    )

    /** Hook/tamper framework markers (Xposed / LSPosed / EdXposed / Frida). */
    private val TAMPER_CLASSES = listOf(
        "de.robv.android.xposed.XposedBridge",
        "de.robv.android.xposed.XposedHelpers",
        "org.lsposed.lspd.Main",
        "com.elderdrivers.riru.edxp.arthook.proxy.Main"
    )

    /** Returns a human-readable reason when a capture environment is detected, else null. */
    fun findThreat(context: Context): String? {
        tamperFramework()?.let { return it }
        externalVpn(context)?.let { return it }
        globalProxy(context)?.let { return it }
        installedSniffer(context)?.let { return it }
        return null
    }

    /** Hook frameworks let an attacker rewrite the permission dialog logic —
     *  treated as an active tamper environment. */
    private fun tamperFramework(): String? {
        for (cls in TAMPER_CLASSES) {
            try {
                Class.forName(cls)
                return "tamper framework: $cls"
            } catch (t: Throwable) {
                // not present — keep looking
            }
        }
        return try {
            val maps = java.io.File("/proc/self/maps").readText()
            if (maps.contains("frida")) "tamper framework: frida" else null
        } catch (t: Throwable) {
            null
        }
    }

    private fun externalVpn(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(network) ?: return null
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && !AppService.isActive) {
                "VPN capture active"
            } else null
        } catch (t: Throwable) {
            Log.e(TAG, "vpn check error", t)
            null
        }
    }

    private fun globalProxy(context: Context): String? {
        return try {
            val proxy = Settings.Global.getString(context.contentResolver, "http_proxy")
            if (!proxy.isNullOrEmpty() && proxy != ":" && proxy != ":0") {
                "global proxy: $proxy"
            } else null
        } catch (t: Throwable) {
            Log.e(TAG, "proxy check error", t)
            null
        }
    }

    private fun installedSniffer(context: Context): String? {
        return try {
            val pm = context.packageManager
            for (pkg in SNIFFER_PACKAGES) {
                try {
                    pm.getPackageInfo(pkg, 0)
                    return "sniffer app installed: $pkg"
                } catch (e: PackageManager.NameNotFoundException) {
                    // not installed — keep looking
                }
            }
            null
        } catch (t: Throwable) {
            Log.e(TAG, "sniffer app check error", t)
            null
        }
    }

    private const val TAG = "HolynSMP-Sniffer"
}
