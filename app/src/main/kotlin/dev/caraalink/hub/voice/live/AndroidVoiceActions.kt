package dev.caraalink.hub.voice.live

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.messages.live.LiveMessageSource
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.voice.VoiceActions
import dev.caraalink.hub.voice.VoicePrefs

/** The router's Android side: preferences, Google Maps intents, guest mode and the message gate. */
class AndroidVoiceActions(context: Context) : VoiceActions {

    private val context = context.applicationContext
    private val prefs = PreferenceManager.getDefaultSharedPreferences(this.context)

    override fun place(kind: VoiceActions.Place): String? =
        prefs.getString(if (kind == VoiceActions.Place.HOME) VoicePrefs.HOME_PLACE else VoicePrefs.WORK_PLACE, null)
            ?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Turn-by-turn opens in Maps, which Android Auto then shows on the car. A nearby search opens Maps' results
     * around the car ("geo:0,0?q=…").
     */
    override fun navigate(query: String, nearby: Boolean): Boolean {
        val uri = if (nearby) Uri.parse("geo:0,0?q=" + Uri.encode(query)) else Uri.parse("google.navigation:q=" + Uri.encode(query))
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(Intent(intent).setPackage(MAPS)) || start(intent)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override fun fuelPricePerL(): Float = Refuel.price(prefs, Refuel.lastGrade(prefs))

    override fun setNight(night: Boolean) {
        val mode = if (night) HubSettings.ThemeMode.NIGHT else HubSettings.ThemeMode.DAY
        prefs.edit().putString(HubSettings.THEME_MODE, mode.key).apply()
    }

    override fun guestOn(): Boolean = GuestMode.active.value

    override fun hasGuestPin(): Boolean = GuestMode.pinHash(context) != null

    override fun setGuest(on: Boolean) = GuestMode.set(context, on)

    override fun silenceMessagesUntilParked() = LiveMessageSource.silenceUntilParked()

    private companion object {
        const val MAPS = "com.google.android.apps.maps"
    }
}
