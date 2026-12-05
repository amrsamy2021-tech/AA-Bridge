package dev.caraalink.hub.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.caraalink.R

/**
 * Notification access for [HubNotificationListener]: check it, open the system page that grants it, and
 * remind the driver once on the phone. Hub settings (WS4) calls [isGranted] and [settingsIntent] for its button.
 */
object NotificationAccess {
    private const val CHANNEL_ID = "hub_media_access"
    private const val NOTIFICATION_ID = 0x4855_4231 // "HUB1"
    private const val PREF_ASKED = "hub_media_access_asked"

    fun component(context: Context) = ComponentName(context, HubNotificationListener::class.java)

    fun isGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** The system page for this listener when the phone has one (Android 11+), else the list of all listeners. */
    fun settingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Asks the system to reconnect the listener, e.g. after the user granted access. */
    fun rebind(context: Context) {
        if (isGranted(context)) runCatching { NotificationListenerService.requestRebind(component(context)) }
    }

    /**
     * Without access, puts one phone notification up ("Show your music and Maps turns on the car"),
     * once per install; tapping it opens the access page. Does nothing once access is granted.
     */
    fun promptOnce(context: Context) {
        if (isGranted(context)) return
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(PREF_ASKED, false)) return
        prefs.edit().putBoolean(PREF_ASKED, true).apply()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.hub_aa_access_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, settingsIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = context.getString(R.string.hub_aa_access_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(context.getString(R.string.hub_aa_access_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.hub_aa_access_allow), open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}
