package com.holynsmp.app

import android.app.*
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.holynsmp.app.R
import libmitm.Libmitm
import libmitm.Redirector
import libmitm.TUN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface
import java.util.Timer
import java.util.TimerTask


class AppService : VpnService() {

    private var vpnDescriptor: ParcelFileDescriptor? = null
    private var tun: TUN? = null
    private var snifferTimer: Timer? = null

    override fun onCreate() {
        // Self-destruct gate: a marked build must never start its service.
        SelfDestruct.checkAndExit(this)
        val notificationManager = getSystemService(Service.NOTIFICATION_SERVICE) as NotificationManager
        if (notificationManager.getNotificationChannel(CHANNEL_ID) == null) {
            notificationManager.createNotificationChannel(NotificationChannel(CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent ?: return START_NOT_STICKY

        val action = intent.action
        try {
            if (ACTION_START == action) {
                startVPN()
                startForeground(1, createNotification())
            } else if (ACTION_STOP == action) {
                stopVPN()
                stopForeground(true)
                stopSelf()
            } else {
                stopSelf()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "command", t)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun startVPN() {
        val (hasIPv4, hasIPv6) = checkNetState()

        val builder = Builder()
        builder.setBlocking(true)
        builder.setMtu(VPN_MTU)
        builder.setSession("HolynSMP")
        builder.addAllowedApplication(TARGET_PACKAGE)
//        builder.addDnsServer("8.8.8.8")
        // ipv4
        if (hasIPv4) {
            builder.addAddress(PRIVATE_VLAN4_CLIENT, 30)
            builder.addRoute("0.0.0.0", 0)
        }
        // ipv6
        if (hasIPv6) {
            builder.addAddress(PRIVATE_VLAN6_CLIENT, 126)
            builder.addRoute("::", 0)
        }

        val vpnDescriptor = builder.establish() ?: return
        this.vpnDescriptor = vpnDescriptor

        val tun = TUN().apply {
            fileDescriber = vpnDescriptor.fd
            mtu = VPN_MTU
            iPv6Config = when {
                hasIPv4 && hasIPv6 -> Libmitm.IPv6Enable
                hasIPv4 -> Libmitm.IPv6Disable
                hasIPv6 -> Libmitm.IPv6Only
                else -> error("invalid state")
            }
            val forward = TARGET_FORWARD
            udpRedirector = Redirector { _, _, _, _ -> forward }
        }
        this.tun = tun
        tun.start()
        Log.i(TAG, "netstack started")
        startSnifferWatch()
        isActive = true
        instance = this
        try {
            serviceListeners.forEach { it.onServiceStarted() }
        } catch (t: Throwable) {
            Log.e(TAG, "start callback", t)
        }
    }

    override fun onDestroy() {
        stopSnifferWatch()
        super.onDestroy()
    }

    private fun stopVPN() {
        isActive = false
        stopSnifferWatch()
        try {
            serviceListeners.forEach { it.onServiceStopped() }
        } catch (t: Throwable) {
            Log.e(TAG, "stop callback", t)
        }
        tun?.close()
        vpnDescriptor?.close()
    }

    // Background fallback: while the VPN is up, keep watching for capture
    // environments even if the activity is gone.
    private fun startSnifferWatch() {
        stopSnifferWatch()
        snifferTimer = Timer("sniffer-watch", false).apply {
            schedule(object : TimerTask() {
                override fun run() {
                    SnifferGuard.findThreat(this@AppService)?.let { reason ->
                        stopVPN()
                        SelfDestruct.markFromService(this@AppService, reason)
                    }
                }
            }, 1000L, 1000L)
        }
    }

    private fun stopSnifferWatch() {
        snifferTimer?.cancel()
        snifferTimer = null
    }

    private fun checkNetState(): Pair<Boolean, Boolean> {
        val connectivityManager = this.getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.getLinkProperties(connectivityManager.activeNetwork ?: return true to false) ?: return true to false
        val interfaceName = activeNetwork.interfaceName

        val networkInterfaces = NetworkInterface.getNetworkInterfaces()
        while (networkInterfaces.hasMoreElements()) {
            val ni = networkInterfaces.nextElement()
            if (ni.name != interfaceName) continue

            var hasIPv4 = false
            var hasIPv6 = false
            for (addr in ni.interfaceAddresses) {
                if (addr.address is Inet6Address) {
                    hasIPv6 = true
                } else if (addr.address is Inet4Address) {
                    hasIPv4 = true
                }
            }
            return hasIPv4 to hasIPv6
        }

        return true to false
    }

    private fun createNotification(): Notification {
        val flag = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val intent = Intent(this, MainActivity::class.java)
        intent.addCategory(Intent.CATEGORY_LAUNCHER)
        intent.action = Intent.ACTION_MAIN
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, flag)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.proxy_notification, getString(R.string.app_name), TARGET_PACKAGE))
            .setSmallIcon(R.drawable.notification_icon)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher))
            .setOngoing(true)
            .setContentIntent(pendingIntent)

        return builder.build()
    }

    companion object {
        const val ACTION_START = "com.holynsmp.app.vpn.start"
        const val ACTION_STOP = "com.holynsmp.app.vpn.stop"
        const val CHANNEL_ID = "com.holynsmp.app.NOTIFICATION_CHANNEL_ID"

        // Fixed forward target, resolved from native code at runtime so the
        // endpoint strings never appear in the dex.
        val TARGET_PACKAGE: String by lazy { Libmitm.targetPackage() }
        val TARGET_FORWARD: String by lazy { Libmitm.targetForward() }

        const val VPN_MTU = 1500
        const val PRIVATE_VLAN4_CLIENT = "26.26.26.1"
        const val PRIVATE_VLAN6_CLIENT = "da26:2626::1"

        private const val TAG = "HolynSMP"

        lateinit var instance: AppService
            private set
        var isActive = false
        private val serviceListeners = mutableSetOf<ServiceListener>()

        fun addListener(listener: ServiceListener) {
            serviceListeners.add(listener)
        }

        fun removeListener(listener: ServiceListener) {
            serviceListeners.remove(listener)
        }
    }
}