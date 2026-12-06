package dev.caraalink.hub.modules

import android.content.Context
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.VoiceSource
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.voice.CommandRouter
import dev.caraalink.hub.voice.VoiceAssistant
import dev.caraalink.hub.voice.VoicePrefs
import dev.caraalink.hub.voice.live.AndroidSpeaker
import dev.caraalink.hub.voice.live.AndroidSpeechInput
import dev.caraalink.hub.voice.live.AndroidVoiceActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** WS8 voice assistant: Android speech (ar-EG) + the fixed Egyptian command set + text to speech. No AI, no key. */
object VoiceModule {
    fun create(context: Context): VoiceSource {
        val ctx = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        GuestMode.load(ctx)
        val router = CommandRouter(
            servicesOf = {
                CommandRouter.Services(
                    HubServices.drive, HubServices.media, HubServices.prayer, HubServices.fuel, HubServices.parking,
                    HubServices.messages, HubServices.road, HubServices.hazards,
                )
            },
            actions = AndroidVoiceActions(ctx),
        )
        return VoiceAssistant(
            input = AndroidSpeechInput(ctx),
            speaker = AndroidSpeaker(ctx),
            router = router,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            speak = { prefs.getBoolean(VoicePrefs.SPEAK, true) },
        )
    }
}
