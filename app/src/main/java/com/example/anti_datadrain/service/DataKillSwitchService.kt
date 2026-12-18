package com.example.anti_datadrain.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.anti_datadrain.R
import com.example.anti_datadrain.data.DataUsagePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream

class DataKillSwitchService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var packetDropJob: Job? = null
    private val serviceScope = CoroutineScope(Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()

        val action = intent?.action ?: ACTION_START_KILL_SWITCH
        when (action) {
            ACTION_START_KILL_SWITCH -> enableKillSwitch()
            ACTION_STOP_KILL_SWITCH -> disableKillSwitch()
        }
        return START_STICKY
    }

    private fun enableKillSwitch() {
        if (prepare(this) != null) {
            Log.w(TAG, "VPN permission not granted (prepare returned non-null). Disabling kill switch.")
            val prefs = DataUsagePreferences(this)
            prefs.isVpnPermissionRevoked = true
            prefs.isKillSwitchPersistedActive = false
            disableKillSwitch()
            return
        }

        val prefs = DataUsagePreferences(this)
        prefs.isVpnPermissionRevoked = false

        if (vpnInterface != null) {
            Log.d(TAG, "Kill switch VPN is already active.")
            return
        }

        try {
            val builder = Builder()
                .setSession(getString(R.string.vpn_service_session_name))
                .addAddress("10.0.0.2", 32)
                .addAddress("fd00::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setMtu(1500)
                .setBlocking(true)

            val pfd = builder.establish()
            if (pfd == null) {
                Log.e(TAG, "Builder.establish() returned null. Disabling kill switch.")
                disableKillSwitch()
                return
            }

            vpnInterface = pfd
            isActive = true
            prefs.isKillSwitchPersistedActive = true

            packetDropJob?.cancel()
            packetDropJob = serviceScope.launch {
                val inputStream = FileInputStream(pfd.fileDescriptor)
                val buffer = ByteArray(32768)
                try {
                    while (isActive && vpnInterface != null) {
                        val bytesRead = inputStream.read(buffer)
                        if (bytesRead <= 0) break
                        // Discard packet into sink
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Packet drop loop stopped: ${e.message}")
                }
            }

            Log.i(TAG, "EVATIS Data Guard VPN Kill-Switch activated successfully with packet-drop loop.")
            broadcastStatus(active = true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to activate VPN Kill-Switch", e)
            disableKillSwitch()
        }
    }

    private fun disableKillSwitch() {
        try {
            packetDropJob?.cancel()
            packetDropJob = null
            vpnInterface?.close()
            vpnInterface = null
            isActive = false
            DataUsagePreferences(this).isKillSwitchPersistedActive = false
            Log.i(TAG, "EVATIS Data Guard VPN Kill-Switch deactivated.")
            broadcastStatus(active = false)
        } catch (e: Exception) {
            Log.e(TAG, "Error closing VPN interface", e)
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startForegroundNotification() {
        val channelId = CHANNEL_ID
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.kill_switch_active_title))
            .setContentText(getString(R.string.kill_switch_active_desc))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun broadcastStatus(active: Boolean) {
        val intent = Intent(ACTION_STATUS_CHANGED).apply {
            putExtra(EXTRA_IS_ACTIVE, active)
        }
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        disableKillSwitch()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DataKillSwitchService"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "evatis_kill_switch_channel"

        const val ACTION_START_KILL_SWITCH = "com.example.anti_datadrain.ACTION_START_KILL_SWITCH"
        const val ACTION_STOP_KILL_SWITCH = "com.example.anti_datadrain.ACTION_STOP_KILL_SWITCH"
        const val ACTION_STATUS_CHANGED = "com.example.anti_datadrain.ACTION_KILL_SWITCH_STATUS_CHANGED"
        const val EXTRA_IS_ACTIVE = "extra_is_active"

        var isActive: Boolean = false
            private set

        fun startKillSwitch(context: Context) {
            val intent = Intent(context, DataKillSwitchService::class.java).apply {
                action = ACTION_START_KILL_SWITCH
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopKillSwitch(context: Context) {
            val intent = Intent(context, DataKillSwitchService::class.java).apply {
                action = ACTION_STOP_KILL_SWITCH
            }
            context.startService(intent)
        }
    }
}
