package dev.caraalink.hub.wallet

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.caraalink.R
import dev.caraalink.hub.core.CarDocument
import dev.caraalink.hub.modules.StoreModule
import dev.caraalink.hub.ui.wallet.docLabelRes
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Daily phone reminders for the car papers (FEATURES-v3 F5, U-WL-2): WorkManager runs [Worker] once a day; each
 * paper is announced once when its reminder window opens and once on the expiry day ([DocReminder]).
 */
object DocReminders {
    const val CHANNEL_ID = "hub_papers"
    private const val WORK = "hub_doc_reminders"
    private const val NOTIFICATION_BASE = 4200

    /** Starts the daily check (idempotent: an existing schedule is kept). */
    fun schedule(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Worker>(1, TimeUnit.DAYS).build(),
            )
        }
    }

    /** Checks right away, for example after a paper was added or renewed. */
    fun checkNow(context: Context) {
        runCatching { WorkManager.getInstance(context.applicationContext).enqueue(OneTimeWorkRequestBuilder<Worker>().build()) }
    }

    /** Announces what is due today; returns how many notifications were posted. */
    suspend fun run(context: Context, docs: List<CarDocument>, today: LocalDate): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        var posted = 0
        for (doc in docs) {
            val key = DocReminder.memoKey(doc)
            val last = prefs.getString(key, null)?.let { runCatching { DocReminder.Stage.valueOf(it) }.getOrNull() }
            val stage = DocReminder.toAnnounce(doc, today, last) ?: continue
            if (notify(context, doc, stage, today)) {
                prefs.edit().putString(key, stage.name).apply()
                posted++
            }
        }
        return posted
    }

    private fun notify(context: Context, doc: CarDocument, stage: DocReminder.Stage, today: LocalDate): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.hub_doc_channel), NotificationManager.IMPORTANCE_HIGH))
        }
        val name = doc.title ?: context.getString(docLabelRes(doc.kind))
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val expires = DocReminder.expiresOn(doc)
        val title = if (stage == DocReminder.Stage.EXPIRED) {
            context.getString(R.string.hub_doc_notif_expired, name)
        } else {
            context.getString(R.string.hub_doc_notif_soon, name, DocReminder.daysLeft(doc, today).toInt())
        }
        val text = context.getString(R.string.hub_doc_notif_text, expires.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)))
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val tap = launch?.let {
            android.app.PendingIntent.getActivity(context, NOTIFICATION_BASE + doc.id.toInt(), it, android.app.PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_BASE + doc.id.toInt(), n)
        return true
    }

    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val docs = StoreModule.create(applicationContext).documents.documents.first()
            run(applicationContext, docs, LocalDate.now())
            return Result.success()
        }
    }
}
