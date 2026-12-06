package dev.caraalink.hub.ui.parked

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.calc.ParkMeter
import dev.caraalink.hub.core.HubSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The parking meter (FEATURES-v3 F4): one end time in preferences, shared by the car's Parked screen and the
 * phone notification. Every change refreshes the countdown notification and the warn / over alarms.
 */
object ParkMeterStore {
    const val PREF_END_MS = "hub_park_meter_end_ms"

    private val state = MutableStateFlow(ParkMeter())
    private var listening = false
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == PREF_END_MS) state.value = read(p)
    }

    /** Live meter state; the first call starts following the preference. */
    fun meter(context: Context): StateFlow<ParkMeter> {
        val p = PreferenceManager.getDefaultSharedPreferences(context)
        synchronized(this) {
            if (!listening) {
                state.value = read(p)
                p.registerOnSharedPreferenceChangeListener(listener)
                listening = true
            }
        }
        return state.asStateFlow()
    }

    fun add(context: Context, minutes: Int, nowMs: Long = System.currentTimeMillis()) =
        write(context, read(prefs(context)).add(minutes, nowMs), nowMs)

    fun stop(context: Context) = write(context, ParkMeter(), System.currentTimeMillis())

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    private fun read(p: SharedPreferences): ParkMeter = ParkMeter(p.getLong(PREF_END_MS, 0L).takeIf { it > 0L })

    private fun write(context: Context, m: ParkMeter, nowMs: Long) {
        val app = context.applicationContext
        val p = prefs(app)
        p.edit().putLong(PREF_END_MS, m.endsAtMs ?: 0L).apply()
        state.value = m
        ParkMeterAlerts.update(app, m, HubSettings.read(p).parkMeterWarnMin, nowMs)
    }
}

/** Countdown notification and the two alarms (a warning before the end, then "over"). */
object ParkMeterAlerts {
    const val CHANNEL_ID = "hub_park_meter"
    const val NOTIFICATION_ID = 4108
    internal const val ACTION_ADD = "dev.caraalink.hub.PARK_METER_ADD"
    internal const val ACTION_STOP = "dev.caraalink.hub.PARK_METER_STOP"
    internal const val ACTION_WARN = "dev.caraalink.hub.PARK_METER_WARN"
    internal const val ACTION_OVER = "dev.caraalink.hub.PARK_METER_OVER"
    internal const val EXTRA_MINUTES = "minutes"
    private const val REQ_WARN = 1
    private const val REQ_OVER = 2

    fun update(context: Context, m: ParkMeter, warnMin: Int, nowMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(alarm(context, ACTION_WARN, REQ_WARN))
        am.cancel(alarm(context, ACTION_OVER, REQ_OVER))
        val end = m.endsAtMs
        if (end == null || end <= nowMs) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            return
        }
        m.warnAtMs(warnMin, nowMs)?.let { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it, alarm(context, ACTION_WARN, REQ_WARN)) }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, alarm(context, ACTION_OVER, REQ_OVER))
        post(context, end, context.getString(R.string.hub_meter_notif_title), ongoing = true)
    }

    /** Pending intents for the parked notification's "start the meter" buttons. */
    fun startActions(context: Context): List<NotificationCompat.Action> = ParkMeter.STEPS_MIN.map { min ->
        NotificationCompat.Action(
            0, context.getString(R.string.hub_meter_action, min.toString()),
            PendingIntent.getBroadcast(
                context, 100 + min,
                Intent(context, ParkMeterReceiver::class.java).setAction(ACTION_ADD).putExtra(EXTRA_MINUTES, min),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
    }

    internal fun post(context: Context, endMs: Long, text: String, ongoing: Boolean, alert: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.hub_meter_channel), NotificationManager.IMPORTANCE_HIGH),
            )
        }
        val step = ParkMeter.STEPS_MIN.first()
        val b = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(text)
            .setWhen(endMs)
            .setShowWhen(true)
            .setUsesChronometer(ongoing)
            .setChronometerCountDown(ongoing)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(!alert)
            .addAction(0, context.getString(R.string.hub_meter_add, step.toString()), broadcast(context, ACTION_ADD, 200, step))
            .addAction(0, context.getString(R.string.hub_meter_stop), broadcast(context, ACTION_STOP, 201, 0))
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, b.build())
    }

    private fun alarm(context: Context, action: String, req: Int): PendingIntent = broadcast(context, action, req, 0)

    private fun broadcast(context: Context, action: String, req: Int, minutes: Int): PendingIntent = PendingIntent.getBroadcast(
        context, req, Intent(context, ParkMeterReceiver::class.java).setAction(action).putExtra(EXTRA_MINUTES, minutes),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Handles the notification buttons and the two alarms. Not exported: only this app's pending intents reach it. */
class ParkMeterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ParkMeterAlerts.ACTION_ADD -> ParkMeterStore.add(context, intent.getIntExtra(ParkMeterAlerts.EXTRA_MINUTES, ParkMeter.STEPS_MIN.first()))
            ParkMeterAlerts.ACTION_STOP -> ParkMeterStore.stop(context)
            ParkMeterAlerts.ACTION_WARN -> {
                val m = ParkMeterStore.meter(context).value
                val end = m.endsAtMs ?: return
                val left = ((m.remainingMs(System.currentTimeMillis()) ?: 0L) + 59_999) / 60_000
                ParkMeterAlerts.post(context, end, context.getString(R.string.hub_meter_notif_warn, left.toString()), ongoing = true, alert = true)
            }
            ParkMeterAlerts.ACTION_OVER -> {
                val end = ParkMeterStore.meter(context).value.endsAtMs ?: return
                ParkMeterAlerts.post(context, end, context.getString(R.string.hub_meter_notif_over), ongoing = false, alert = true)
            }
        }
    }
}
