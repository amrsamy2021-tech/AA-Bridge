package dev.caraalink.hub.ui.parked

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.ParkingRepo
import dev.caraalink.hub.core.ParkingSpot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Phone notification "عربيتك هنا" for a saved parking spot; tapping it opens Google Maps (or any map app)
 * at the spot. Each spot is announced once, even across restarts.
 */
object ParkedNotifier {
    const val CHANNEL_ID = "hub_parking"
    const val NOTIFICATION_ID = 4107
    private const val LAST_SHOWN_KEY = "hub_parking_notified_at"

    /** geo: link with a labelled pin; Google Maps opens it, other map apps understand it too. */
    fun mapsUri(spot: ParkingSpot): Uri {
        val ll = String.format(Locale.US, "%.6f,%.6f", spot.lat, spot.lon)
        return Uri.parse("geo:$ll?q=" + Uri.encode("$ll(${spot.label ?: "P"})"))
    }

    fun mapsIntent(spot: ParkingSpot): Intent =
        Intent(Intent.ACTION_VIEW, mapsUri(spot)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Shows the notification for [spot] unless that spot was already announced. Returns true if shown. */
    fun notify(context: Context, spot: ParkingSpot): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getLong(LAST_SHOWN_KEY, 0L) >= spot.atMs) return false
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.hub_parked_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val tap = PendingIntent.getActivity(
            context, NOTIFICATION_ID, mapsIntent(spot), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(context.getString(R.string.hub_parked_notif_title))
            .setContentText(spot.label ?: context.getString(R.string.hub_parked_notif_text))
            .setSubText(context.getString(R.string.hub_parked_notif_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            // Paid parking? Start the meter right from here (FEATURES-v3 F4).
            .apply { ParkMeterAlerts.startActions(context).forEach { addAction(it) } }
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
        prefs.edit().putLong(LAST_SHOWN_KEY, spot.atMs).apply()
        return true
    }

    /** Announces every new spot [repo] saves while [scope] lives. Call once where the app starts the Hub. */
    fun watch(context: Context, repo: ParkingRepo, scope: CoroutineScope): Job = scope.launch {
        repo.last.filterNotNull().collect { notify(context.applicationContext, it) }
    }
}
