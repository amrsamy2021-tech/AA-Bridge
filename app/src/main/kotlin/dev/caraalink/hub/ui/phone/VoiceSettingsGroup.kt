package dev.caraalink.hub.ui.phone

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.guest.GuestMode
import dev.caraalink.hub.guest.GuestPin
import dev.caraalink.ui.theme.Dash
import dev.caraalink.hub.voice.VoicePrefs

/**
 * Phone side of WS8 (FEATURES-v3 F11–F13): voice assistant on/off, mic permission, home and work for
 * «روّحني», auto-reply while driving, and the guest PIN. Every change is saved as it is made.
 */
@Composable
internal fun VoiceSettingsGroup(prefs: SharedPreferences? = null) {
    val context = LocalContext.current
    val p = prefs ?: remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var v by remember { mutableStateOf(HubSettings.read(p)) }
    fun edit(block: SharedPreferences.Editor.() -> Unit) { p.edit().apply(block).apply(); v = HubSettings.read(p) }

    SectionTitle(stringResource(R.string.hub_set_voice))
    Group {
        SwitchRow(stringResource(R.string.hub_set_voice_on), stringResource(R.string.hub_set_voice_on_hint), v.voiceOn, "hubset_voice_on") { on ->
            edit { putBoolean(HubSettings.VOICE_ON, on) }
        }
        if (v.voiceOn) {
            Divider()
            var speak by remember { mutableStateOf(p.getBoolean(VoicePrefs.SPEAK, true)) }
            SwitchRow(stringResource(R.string.hub_set_voice_speak), null, speak, "hubset_voice_speak") { on ->
                p.edit().putBoolean(VoicePrefs.SPEAK, on).apply(); speak = on
            }
            Divider()
            MicRow(context)
            Divider()
            TextPref(p, VoicePrefs.HOME_PLACE, R.string.hub_set_voice_home, "hubset_voice_home")
            TextPref(p, VoicePrefs.WORK_PLACE, R.string.hub_set_voice_work, "hubset_voice_work")
        }
    }
    Group {
        SwitchRow(stringResource(R.string.hub_set_autoreply), stringResource(R.string.hub_set_autoreply_hint), v.autoReplyOn, "hubset_autoreply_on") { on ->
            edit { putBoolean(HubSettings.AUTOREPLY_ON, on) }
        }
        if (v.autoReplyOn) {
            Divider()
            TextPref(p, HubSettings.AUTOREPLY_TEXT, R.string.hub_set_autoreply_text, "hubset_autoreply_text", placeholder = "أنا سايق دلوقتي، هكلمك أول ما أوصل.")
            TextPref(p, HubSettings.AUTOREPLY_ALLOW, R.string.hub_set_autoreply_allow, "hubset_autoreply_allow")
        }
    }
    Group { GuestRows(context, v.guestOn) { on -> GuestMode.set(context, on); v = HubSettings.read(p) } }
}

@Composable
private fun MicRow(context: Context) {
    var granted by remember { mutableStateOf(micGranted(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    Column(Modifier.padding(16.dp)) {
        Row {
            Chip(
                stringResource(if (granted) R.string.hub_set_voice_mic_ok else R.string.hub_set_voice_mic), granted, "hubset_voice_mic",
                Modifier.weight(1f),
            ) { if (!granted) ask.launch(Manifest.permission.RECORD_AUDIO) }
        }
        Text(stringResource(R.string.hub_set_voice_offline), color = Dash.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun micGranted(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

@Composable
private fun TextPref(p: SharedPreferences, key: String, label: Int, tag: String, placeholder: String? = null) {
    var text by remember { mutableStateOf(p.getString(key, null).orEmpty()) }
    OutlinedTextField(
        value = text,
        onValueChange = { new ->
            text = new.take(MAX_TEXT)
            p.edit().putString(key, text.trim()).apply()
        },
        label = { Text(stringResource(label)) },
        placeholder = if (placeholder != null) { { Text(placeholder, color = Dash.Muted) } } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag(tag),
    )
}

/** Guest PIN (saved hashed as soon as 4 digits are typed) and the guest switch, which needs a PIN. */
@Composable
private fun GuestRows(context: Context, on: Boolean, setOn: (Boolean) -> Unit) {
    var hasPin by remember { mutableStateOf(GuestMode.pinHash(context) != null) }
    var pin by remember { mutableStateOf("") }
    SwitchRow(
        stringResource(R.string.hub_set_guest),
        stringResource(if (hasPin) R.string.hub_set_guest_hint else R.string.hub_set_guest_need_pin),
        on && hasPin, "hubset_guest_on",
    ) { want -> if (hasPin || !want) setOn(want) }
    Divider()
    OutlinedTextField(
        value = pin,
        onValueChange = { new ->
            pin = new.filter(Char::isDigit).take(GuestPin.LENGTH)
            if (GuestPin.isValid(pin)) { GuestMode.setPin(context, pin); hasPin = true; pin = "" }
        },
        label = { Text(stringResource(R.string.hub_set_guest_pin)) },
        supportingText = if (hasPin) { { Text(stringResource(R.string.hub_set_guest_pin_saved), color = Dash.Teal) } } else null,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("hubset_guest_pin"),
    )
    if (hasPin) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Chip(stringResource(R.string.hub_set_guest_pin_remove), false, "hubset_guest_pin_remove", Modifier.weight(1f)) {
                GuestMode.setPin(context, null); hasPin = false; setOn(false)
            }
        }
    }
}

private const val MAX_TEXT = 160
