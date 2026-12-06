package dev.caraalink.hub.ui.eq

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.audio.eq.EqPrefs
import dev.caraalink.hub.audio.eq.EqPreset
import dev.caraalink.hub.audio.eq.EqSettings

/**
 * The equalizer settings a screen edits. Every change is written to [EqPrefs] at once, which is what makes the
 * sound follow the finger (HubEq listens to the same prefs); edits made elsewhere (car vs phone) flow back in.
 */
class EqEditor internal constructor(private val prefs: SharedPreferences?, initial: EqSettings) {
    var settings by mutableStateOf(initial.normalized())
        private set

    fun update(change: (EqSettings) -> EqSettings) {
        val next = change(settings).normalized()
        if (next == settings) return
        settings = next
        prefs?.let { EqPrefs.write(it, next) }
    }

    internal fun reload(p: SharedPreferences) {
        settings = EqPrefs.read(p)
    }
}

@Composable
fun rememberEqEditor(): EqEditor {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val editor = remember(prefs) { EqEditor(prefs, EqPrefs.read(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == null || key in EqPrefs.KEYS) editor.reload(p)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return editor
}

@StringRes
internal fun EqPreset.labelRes(): Int = when (this) {
    EqPreset.FLAT -> R.string.hub_eq_preset_flat
    EqPreset.BASS -> R.string.hub_eq_preset_bass
    EqPreset.TARAB -> R.string.hub_eq_preset_tarab
    EqPreset.QURAN -> R.string.hub_eq_preset_quran
    EqPreset.ROCK -> R.string.hub_eq_preset_rock
    EqPreset.POP -> R.string.hub_eq_preset_pop
    EqPreset.NIGHT -> R.string.hub_eq_preset_night
    EqPreset.CAR -> R.string.hub_eq_preset_car
}

/** The label for whatever curve is active: a preset's name or "مخصّص". */
@StringRes
internal fun EqSettings.presetLabelRes(): Int = EqPreset.of(preset)?.labelRes() ?: R.string.hub_eq_custom
