package dev.caraalink.hub.road

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.caraalink.hub.modules.RoadModule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * Keeps the offline road data fresh (FEATURES-v3 F8, agreed with Amr): once a week, only on Wi-Fi (unmetered)
 * while charging, so it never touches the mobile bundle. «حدّث دلوقتي» runs the same work at once on any network.
 */
class RoadRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = RoadModule.repository(applicationContext)
        val force = inputData.getBoolean(KEY_FORCE, false)
        val failed = runCatching { repo.refreshRegion(here = RoadModule.lastPosition(), force = force) }
            .onFailure { Log.w(TAG, "refresh failed: ${it.message}", it) }
            .getOrElse { return Result.retry() }
        // Some tiles failed (servers busy): WorkManager retries later with backoff; the rest is already saved.
        return if (failed > 0 && runAttemptCount < 3) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "HubRoad"
        private const val WEEKLY = "hub_road_weekly"
        private const val NOW = "hub_road_now"
        private const val KEY_FORCE = "force"

        /**
         * Weekly refresh on any network while the battery is not low, or cancelled when the setting is off. Safe to
         * call on every start. Car test 4: it used to wait for Wi-Fi *and* a charger, which a phone that lives in the
         * car on mobile data never sees, so the cameras never downloaded. UPDATE moves old installs to the new rules.
         */
        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WEEKLY)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<RoadRefreshWorker>(7, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WEEKLY, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        /** «حدّث دلوقتي»: every tile of the region, any network. */
        fun refreshNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<RoadRefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY_FORCE to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, req)
        }

        /** True while «حدّث دلوقتي» is queued or running (the button shows a spinner). */
        fun nowRunning(context: Context): Flow<Boolean> {
            // On a device App Startup always initialises WorkManager; host-side tests (Robolectric) don't.
            if (!WorkManager.isInitialized()) return flowOf(false)
            return WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NOW).map { infos ->
                infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
            }
        }
    }
}
