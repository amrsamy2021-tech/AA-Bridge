package dev.caraalink.hub.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import dev.caraalink.hub.core.DriveSource
import dev.caraalink.hub.core.DriveState
import dev.caraalink.hub.core.MotionEvent
import dev.caraalink.hub.core.MotionEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The phone's linear-acceleration and gravity sensors through [MotionEngine]. Sensors run only while someone
 * listens to [events] and the car is moving (battery, FEATURES-v3 §6), at SENSOR_DELAY_GAME on their own thread.
 * Events carry the GPS position and heading of the moment they happened.
 */
class LiveMotionEvents(context: Context, private val drive: DriveSource) : MotionEvents {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val linearSensor = sensors?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gravitySensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = MotionEngine()

    private val _events = MutableSharedFlow<MotionEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<MotionEvent> = _events.asSharedFlow()
    private val _mounted = MutableStateFlow(false)
    override val mounted: StateFlow<Boolean> = _mounted.asStateFlow()

    @Volatile private var lastDrive = DriveState()
    private var thread: HandlerThread? = null
    private val gravity = FloatArray(3)
    private var haveGravity = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            when (e.sensor.type) {
                Sensor.TYPE_GRAVITY -> { e.values.copyInto(gravity, 0, 0, 3); haveGravity = true }
                Sensor.TYPE_LINEAR_ACCELERATION -> if (haveGravity) {
                    val d = lastDrive
                    for (ev in engine.onSample(System.currentTimeMillis(), e.values.copyOf(3), gravity.copyOf())) {
                        if (ev is MotionEvent.Mounted) _mounted.value = ev.mounted
                        _events.tryEmit(ev.at(d))
                    }
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        if (linearSensor == null || gravitySensor == null) Log.i(TAG, "no linear-acceleration/gravity sensor: motion events off")
        // Drive state is read only while someone listens: an idle collector would keep the GPS on.
        scope.launch {
            _events.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                if (!watched) { stopSensors(); return@collectLatest }
                drive.state.collect { s ->
                    lastDrive = s
                    if (s.hasFix) engine.onSpeed(System.currentTimeMillis(), s.speedKmh)
                    if (s.moving) startSensors() else stopSensors()
                }
            }
        }
    }

    @Synchronized
    private fun startSensors() {
        val lin = linearSensor ?: return
        val grav = gravitySensor ?: return
        if (thread != null) return
        val t = HandlerThread("hub-motion").also { it.start() }
        thread = t
        val handler = Handler(t.looper)
        sensors?.registerListener(listener, grav, SensorManager.SENSOR_DELAY_GAME, handler)
        sensors?.registerListener(listener, lin, SensorManager.SENSOR_DELAY_GAME, handler)
        Log.i(TAG, "sensors on")
    }

    @Synchronized
    private fun stopSensors() {
        val t = thread ?: return
        sensors?.unregisterListener(listener)
        t.quitSafely()
        thread = null
        haveGravity = false
        Log.i(TAG, "sensors off")
    }

    /** The engine knows no position; stamp the event with where the car was. */
    private fun MotionEvent.at(d: DriveState): MotionEvent = when (this) {
        is MotionEvent.Bump -> copy(lat = d.lat, lon = d.lon, bearingDeg = d.bearing)
        is MotionEvent.HardBrake -> copy(lat = d.lat, lon = d.lon)
        is MotionEvent.HardAccel -> copy(lat = d.lat, lon = d.lon)
        is MotionEvent.Mounted -> this
    }

    private companion object { const val TAG = "HubMotion" }
}
