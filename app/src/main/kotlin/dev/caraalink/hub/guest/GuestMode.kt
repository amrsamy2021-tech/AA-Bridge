package dev.caraalink.hub.guest

import android.content.Context
import androidx.preference.PreferenceManager
import dev.caraalink.hub.core.HubSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether guest mode is on, live for every car screen (the Hub's settings snapshot is read once per show, but
 * guest mode can change from the car mid-drive). Backed by `hub_guest_on`; the PIN hash by `hub_guest_pin_hash`.
 */
object GuestMode {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _unlockAsked = MutableStateFlow(false)
    /** The driver tapped «ضيوف» to end guest mode: the PIN pad shows over the current screen. */
    val unlockAsked: StateFlow<Boolean> = _unlockAsked.asStateFlow()

    fun askUnlock() { _unlockAsked.value = true }
    fun dismissUnlock() { _unlockAsked.value = false }

    /** Reads the saved state; called when the Hub starts. */
    fun load(context: Context) {
        _active.value = PreferenceManager.getDefaultSharedPreferences(context).getBoolean(HubSettings.GUEST_ON, false)
    }

    fun set(context: Context, on: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(HubSettings.GUEST_ON, on).apply()
        _active.value = on
        _unlockAsked.value = false
    }

    fun pinHash(context: Context): String? =
        PreferenceManager.getDefaultSharedPreferences(context).getString(HubSettings.GUEST_PIN_HASH, null)

    /** Saves a new PIN (hashed), or removes it with null. */
    fun setPin(context: Context, pin: String?) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            if (pin == null) remove(HubSettings.GUEST_PIN_HASH) else putString(HubSettings.GUEST_PIN_HASH, GuestPin.hash(pin))
        }.apply()
    }

    /** For tests and the Hub preview. */
    fun setForTest(on: Boolean) { _active.value = on; _unlockAsked.value = false }
}
