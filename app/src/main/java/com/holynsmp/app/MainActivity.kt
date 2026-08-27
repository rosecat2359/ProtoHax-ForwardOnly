package com.holynsmp.app

import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.TextView
import com.holynsmp.app.GlassBallView.State

class MainActivity : Activity(), ServiceListener {

    private lateinit var ball: GlassBallView
    private lateinit var statusText: TextView

    private var soundPool: SoundPool? = null
    private var soundConnectId = 0
    private var soundDisconnectId = 0

    private val mainHandler = Handler(Looper.getMainLooper())

    // Real-time capture-environment polling (1s while the activity is alive).
    private val snifferPoll = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            SnifferGuard.findThreat(this@MainActivity)?.let { reason ->
                SelfDestruct.beginSelfDestruct(this@MainActivity, reason)
                return
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    override fun onResume() {
        super.onResume()
        // Permission screen came back (grant or deny) — the destruct flow
        // must always finish in exit.
        SelfDestruct.continueSelfDestruct(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 0x51D) {
            SelfDestruct.continueSelfDestruct(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Self-destruct gate: a marked build must never start again.
        SelfDestruct.checkAndExit(this)
        setContentView(R.layout.activity_main)

        ball = findViewById(R.id.glass_ball)
        statusText = findViewById(R.id.status_text)

        // Reject repackaged or tampered builds before anything can run.
        if (!IntegrityCheck.verifyAll(this)) {
            statusText.text = getString(R.string.integrity_failed)
            ball.isEnabled = false
        }

        ball.setOnClickListener { toggleConnection() }
        val initial = if (AppService.isActive) State.CONNECTED else State.IDLE
        ball.state = initial
        updateStatusText(initial)

        AppService.addListener(this)
        mainHandler.post(snifferPoll)
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacks(snifferPoll)
        AppService.removeListener(this)
        soundPool?.release()
        soundPool = null
    }

    private fun toggleConnection() {
        if (AppService.isActive) {
            emitMessage(AppService.ACTION_STOP)
            haptic(VibrationEffect.createOneShot(18, 55))
        } else {
            val intent = VpnService.prepare(this)
            if (intent != null) {
                startActivityForResult(intent, REQUEST_CODE_VPN)
                return
            }
            startForwarding()
        }
    }

    private fun startForwarding() {
        // The relay needs the game installed; give a clear, direct answer.
        if (packageManager.getLaunchIntentForPackage(AppService.TARGET_PACKAGE) == null) {
            statusText.text = getString(R.string.target_missing, AppService.TARGET_PACKAGE)
            haptic(VibrationEffect.createWaveform(longArrayOf(0, 60, 60, 60), -1))
            return
        }
        ball.state = State.CONNECTING
        statusText.text = getString(R.string.connecting)
        emitMessage(AppService.ACTION_START)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_CODE_VPN && resultCode == RESULT_OK) {
            startForwarding()
        }
    }

    override fun onServiceStarted() {
        runOnUiThread {
            ball.state = State.CONNECTED
            updateStatusText(State.CONNECTED)
            haptic(VibrationEffect.createOneShot(26, 90))
            playConnectSound()
        }
    }

    override fun onServiceStopped() {
        runOnUiThread {
            ball.state = State.IDLE
            updateStatusText(State.IDLE)
            playDisconnectSound()
        }
    }

    private fun initSounds() {
        if (soundPool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()
        soundConnectId = soundPool!!.load(this, R.raw.sound_connect, 1)
        soundDisconnectId = soundPool!!.load(this, R.raw.sound_disconnect, 1)
    }

    private fun playConnectSound() {
        initSounds()
        soundPool?.play(soundConnectId, 1f, 1f, 1, 0, 1f)
    }

    private fun playDisconnectSound() {
        initSounds()
        soundPool?.play(soundDisconnectId, 1f, 1f, 1, 0, 1f)
    }

    private fun updateStatusText(state: State) {
        statusText.text = getString(
            when (state) {
                State.CONNECTED -> R.string.connected
                State.CONNECTING -> R.string.connecting
                State.IDLE -> R.string.tap_to_connect
            }
        )
    }

    private fun emitMessage(msg: String) {
        val intent = Intent(msg)
        intent.setPackage(packageName)
        try {
            startForegroundService(intent)
        } catch (e: Throwable) {
            Log.e(TAG, "emit", e)
        }
    }

    private fun haptic(effect: VibrationEffect) {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(effect)
        }
    }

    companion object {
        private const val REQUEST_CODE_VPN = 1
        private const val TAG = "HolynSMP"
    }
}
