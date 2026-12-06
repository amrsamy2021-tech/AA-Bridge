package dev.caraalink.hub.modules

import android.content.Context
import dev.caraalink.hub.core.MotionEvents
import dev.caraalink.hub.motion.LiveMotionEvents

/** Live motion events (WS7): one sensor engine for bumps now, and the driving score, 0–100 and dashcam later. */
object MotionModule {
    @Volatile private var instance: LiveMotionEvents? = null

    fun create(context: Context): MotionEvents = instance ?: synchronized(this) {
        instance ?: LiveMotionEvents(context.applicationContext, DriveModule.create(context)).also { instance = it }
    }
}
