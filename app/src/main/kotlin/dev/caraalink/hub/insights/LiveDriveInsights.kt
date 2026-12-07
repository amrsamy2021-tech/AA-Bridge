package dev.caraalink.hub.insights

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import dev.caraalink.hub.core.DriveEventRepo
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.PerfRepo
import dev.caraalink.hub.drive.GpsFix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * [DriveInsights] on the phone: fed by the drive source on every fix, it listens to the linear-acceleration
 * sensor only while the car moves during a session (SENSOR_DELAY_GAME, about 50 Hz, more on some Huawei phones),
 * and stores what it finds in Room.
 *
 * Car test 4: the sensor used to report on the main thread, the one that also takes the car's touches and draws
 * the screen. Fixes and samples now both go to one background thread, which also keeps [engine] single-threaded.
 */
class LiveDriveInsights(
    context: Context,
    private val events: DriveEventRepo,
    private val runs: PerfRepo,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val sensors = context.applicationContext.getSystemService(SensorManager::class.java)
    private val accel: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val worker = Handler(HandlerThread("hub-insights").apply { start() }.looper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = DriveInsights()
    private var listening = false

    init {
        // The daily paper reminders (FEATURES-v3 F5) start with the first drive too, not only from Settings.
        dev.caraalink.hub.wallet.DocReminders.schedule(context)
    }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            // Sensor time is nanoseconds since boot: map it onto the wall clock the fixes use.
            val atMs = now() - (SystemClock.elapsedRealtimeNanos() - e.timestamp) / 1_000_000
            store(engine.onAccel(e.values[0], e.values[1], e.values[2], atMs))
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }

    /** Called for every fix the drive engine accepted while a session is on; the work runs on [worker]. */
    fun onFix(fix: GpsFix, state: DriveState) {
        worker.post {
            store(engine.onFix(state, fix.speedMps ?: (state.speedKmh / 3.6f), fix.timeMs))
            setListening(state.moving)
        }
    }

    /** The session ended. */
    fun end() {
        worker.post {
            setListening(false)
            store(engine.end(now()))
        }
    }

    private fun setListening(want: Boolean) {
        val sm = sensors ?: return
        val sensor = accel ?: return
        if (want == listening) return
        listening = want
        if (want) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME, worker)
        else sm.unregisterListener(listener)
    }

    private fun store(out: DriveInsights.Out) {
        if (out.isEmpty) return
        scope.launch {
            runCatching {
                out.events.forEach { events.add(it) }
                out.runs.forEach { runs.add(it) }
            }.onFailure { Log.w(TAG, "insights: ${it.message}", it) }
        }
    }

    private companion object {
        const val TAG = "HubInsights"
    }
}
