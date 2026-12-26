package dev.lantern.apk

import android.app.Notification
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentHashMap

internal class PairingDiscovery(context: Context) {
    private val app = context.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val listeners = mutableListOf<Pair<String, NsdManager.DiscoveryListener>>()
    private val resolving = ConcurrentHashMap.newKeySet<String>()
    private val main = Handler(Looper.getMainLooper())
    private var pairingStarted = false
    private var connectStarted = false

    fun start() {
        createChannel()
        startConnectionDiscovery()
        if (!pairingStarted) {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_PAIR_PORT, 0).apply()
            discover(PAIRING_TYPE, isPairing = true)
            pairingStarted = true
        }
        notifications.notify(SEARCH_ID, baseNotification("Searching for pairing service…")
            .setContentText("Open Wireless debugging and choose Pair device with pairing code.")
            .setOngoing(true)
            .build())
    }

    fun startConnectionDiscovery() {
        if (!connectStarted) {
            discover(CONNECT_TYPE, isPairing = false)
            connectStarted = true
        }
    }

    fun stop() {
        listeners.toList().forEach { (type, listener) -> runCatching { nsd.stopServiceDiscovery(listener) } }
        listeners.clear()
        pairingStarted = false
        connectStarted = false
        notifications.cancel(SEARCH_ID)
    }

    private fun discover(type: String, isPairing: Boolean) {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains(if (isPairing) "adb-tls-pairing" else "adb-tls-connect")) return
                if (!resolving.add(serviceInfo.serviceName)) return
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { resolving.remove(info.serviceName) }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        resolving.remove(info.serviceName)
                        val host = info.host?.hostAddress ?: return
                        if (isPairing) {
                            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString(KEY_PAIR_HOST, host).putInt(KEY_PAIR_PORT, info.port).apply()
                            main.post {
                                notifications.notify(PAIRING_ID, pairingNotification())
                            }
                        } else {
                            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString(KEY_CONNECT_HOST, host).putInt(KEY_CONNECT_PORT, info.port).apply()
                        }
                    }
                })
            }
        }
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener); listeners += type to listener }
    }

    private fun pairingNotification(): Notification {
        val replyIntent = Intent(app, PairingCodeReceiver::class.java).setAction(PairingCodeReceiver.ACTION_PAIR)
        val replyPending = PendingIntent.getBroadcast(app, 1, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val input = RemoteInput.Builder(PairingCodeReceiver.REMOTE_INPUT_KEY)
            .setLabel("6-digit pairing code")
            .setAllowFreeFormInput(true)
            .build()
        val action = Notification.Action.Builder(android.R.drawable.ic_menu_send, "Pair", replyPending)
            .addRemoteInput(input)
            .build()
        return baseNotification("Pairing service found")
            .setContentText("Enter the code shown by Android Wireless debugging.")
            .setCategory(Notification.CATEGORY_STATUS)
            .setAutoCancel(false)
            .addAction(action)
            .build()
    }

    private fun baseNotification(title: String): Notification.Builder = Notification.Builder(app, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(title)
        .setColor(0xFF7137A5.toInt())
        .setVisibility(Notification.VISIBILITY_PUBLIC)

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            notifications.createNotificationChannel(NotificationChannel(
                CHANNEL_ID, "Lantern pairing", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Wireless debugging pairing prompts" })
        }
    }

    companion object {
        const val PREFS = "lantern_connection"
        const val KEY_PAIR_HOST = "pair_host"
        const val KEY_PAIR_PORT = "pair_port"
        const val KEY_CONNECT_HOST = "connect_host"
        const val KEY_CONNECT_PORT = "connect_port"
        const val KEY_PAIRED = "paired"
        const val SEARCH_ID = 8101
        const val PAIRING_ID = 8102
        private const val CHANNEL_ID = "lantern_pairing"
        private const val PAIRING_TYPE = "_adb-tls-pairing._tcp."
        private const val CONNECT_TYPE = "_adb-tls-connect._tcp."
    }
}

