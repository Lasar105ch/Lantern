package dev.lantern.apk

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flyfishxu.kadb.Kadb
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread

class PairingCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PAIR) return
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REMOTE_INPUT_KEY)?.toString().orEmpty().filter(Char::isDigit)
        val prefs = context.getSharedPreferences(PairingDiscovery.PREFS, Context.MODE_PRIVATE)
        val host = prefs.getString(PairingDiscovery.KEY_PAIR_HOST, null)
        val port = prefs.getInt(PairingDiscovery.KEY_PAIR_PORT, 0)
        val pending = goAsync()
        thread(name = "LanternPair") {
            val result = try {
                require(code.length == 6) { "Enter all 6 digits." }
                require(!host.isNullOrBlank() && port > 0) { "Pairing service not found yet. Try opening the Android pairing dialog again." }
                KadbIdentity.ensure(context)
                runBlocking { Kadb.pair(host, port, code) }
                prefs.edit().putBoolean(PairingDiscovery.KEY_PAIRED, true).apply()
                "Paired. Return to Lantern to finish setup."
            } catch (error: Exception) {
                "Pairing didn’t work: ${error.message ?: "check the code and try again"}"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            manager.notify(PairingDiscovery.PAIRING_ID, Notification.Builder(context, "lantern_pairing")
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(if (prefs.getBoolean(PairingDiscovery.KEY_PAIRED, false)) "Lantern paired" else "Lantern pairing")
                .setContentText(result)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
            pending.finish()
        }
    }

    companion object {
        const val ACTION_PAIR = "dev.lantern.apk.PAIR_CODE"
        const val REMOTE_INPUT_KEY = "pairing_code"
    }
}

