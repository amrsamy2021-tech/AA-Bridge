package dev.caraalink.hub.ui.phone

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.media.NotificationAccess
import dev.caraalink.aa.AaKeyboard
import dev.caraalink.hub.ui.aa.AaBarSide
import dev.caraalink.hub.ui.aa.AaSplitSide
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.ui.theme.Dash
import java.io.File
import java.util.Locale
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.caraalink.hub.core.FuelFill
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.fuel.FuelGrade
import dev.caraalink.hub.ui.fuel.Refuel
import dev.caraalink.hub.ui.fuel.RefuelFlow
import dev.caraalink.hub.ui.speedo.SpeedoStyle
import dev.caraalink.hub.ui.speedo.StyledSpeedGauge
import dev.caraalink.hub.ui.trips.dayLabel
import java.time.LocalDate
import java.time.ZoneId

/**
 * Phone-side Hub settings, shown inside the app's Settings screen (one call in ui/SettingsScreen.kt).
 * Everything writes through [HubSettingsStore]; the car screen reads it the next time the Hub shows.
 * When the Hub is off, only the on/off switch is shown and the app behaves like v1.3.0.
 * [liveData] shows the fuel log, which needs the Hub's data (installed on first use); tests leave it off.
 */
@Composable
fun HubSettingsSection(store: HubSettingsStore? = null, liveData: Boolean = store == null) {
    val context = LocalContext.current
    val s = store ?: remember { HubSettingsStore(PreferenceManager.getDefaultSharedPreferences(context)) }
    var v by remember { mutableStateOf(s.read()) }
    fun update(write: () -> Unit) { write(); v = s.read() }

    SectionTitle(stringResource(R.string.hub_set_title))
    Group {
        SwitchRow(
            stringResource(R.string.hub_set_enabled),
            if (v.hubEnabled) null else stringResource(R.string.hub_set_enabled_off),
            v.hubEnabled, "hubset_enabled",
        ) { on -> update { s.setEnabled(on) } }
    }
    if (!v.hubEnabled) return

    // Look
    Group {
        Label(stringResource(R.string.hub_set_theme))
        ThemePreview(v.theme, v.speedLimitKmh)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.hub_set_theme_0, R.string.hub_set_theme_1, R.string.hub_set_theme_2).forEachIndexed { i, res ->
                Chip(stringResource(res), v.theme == i, "hubset_theme_$i", Modifier.weight(1f)) { update { s.setTheme(i) } }
            }
        }
        Divider()
        OwnerField(v.ownerName) { name -> update { s.setOwnerName(name) } }
    }

    // Driving
    Group {
        StepperRow(
            stringResource(R.string.hub_set_limit), stringResource(R.string.hub_kmh_value, v.speedLimitKmh.toString()), "hubset_limit",
            onMinus = { update { s.setSpeedLimit(v.speedLimitKmh - 5) } }, onPlus = { update { s.setSpeedLimit(v.speedLimitKmh + 5) } },
        )
        Divider()
        SpeedoStylePicker(s, v.theme, v.speedLimitKmh)
        Divider()
        SwitchRow(stringResource(R.string.hub_set_alert_sound), null, v.speedAlertSound, "hubset_alert") { on -> update { s.setAlertSound(on) } }
        Divider()
        Label(stringResource(R.string.hub_set_aa_layout))
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                HubSettings.AaLayout.FULL_BAR to R.string.hub_set_aa_full_bar,
                HubSettings.AaLayout.SPLIT to R.string.hub_set_aa_split,
                HubSettings.AaLayout.PLAIN to R.string.hub_set_aa_plain,
            ).forEach { (layout, res) ->
                Chip(stringResource(res), v.aaLayout == layout, "hubset_aa_${layout.key}", Modifier.weight(1f)) { update { s.setAaLayout(layout) } }
            }
        }
        AaChoices(v.aaLayout)
        Divider()
        FuelGrade.entries.forEach { g ->
            Divider()
            var price by remember { mutableStateOf(s.fuelPrice(g)) }
            StepperRow(
                stringResource(R.string.hub_set_fuel_price_grade, g.key), String.format(Locale.US, "%.2f", price), "hubset_fuel_${g.key}",
                onMinus = { update { s.setFuelPrice(g, price - 0.25f) }; price = s.fuelPrice(g) },
                onPlus = { update { s.setFuelPrice(g, price + 0.25f) }; price = s.fuelPrice(g) },
            )
        }
    }

    // Fuel log: add and edit fills from the phone, with the same sheet as the car.
    if (liveData) FuelLog(v.theme)

    // Equalizer (PLAN §8 row 28): same panel as the car, in a dialog.
    EqSettingsGroup(v.theme)

    // Day/night and Ramadan themes, adhkar, smart Welcome, parking meter (FEATURES-v3 wave 1).
    SmartDaySettingsGroup(s, v) { write -> update(write) }
    // Car wallet and monthly report (FEATURES-v3 F5/F6, WS6).
    WalletSettingsGroup(liveData)
    // Cameras, limits, bumps and the break reminder (WS7).
    RoadSettingsGroup(liveData)
    // Voice assistant, driving mode (auto-reply) and guest mode (WS8, FEATURES-v3 F11–F13).
    VoiceSettingsGroup()
    // Road trips (FEATURES-v3 F14): auto-start with Maps, travel dua, tank and consumption, start a trip by name.
    TravelSettingsGroup(liveData)

    // Prayer and dua
    var duaVoice by remember { mutableStateOf(s.duaVoice()) }
    var duaSource by remember { mutableStateOf(s.duaSource()) }
    val duaFile = s.duaFile().takeIf { duaSource.startsWith(HubPhoneKeys.DUA_SOURCE_FILE_PREFIX) }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val path = HubSettingsStore.copyIn(context, uri, HubPhoneKeys.FILE_DUA_AUDIO)
            if (path == null) failed(context) else { s.setDuaFile(path); duaSource = s.duaSource() }
        }
    }
    Group {
        SwitchRow(stringResource(R.string.hub_set_adhan), null, v.adhanEnabled, "hubset_adhan") { on -> update { s.setAdhan(on) } }
        if (v.adhanEnabled) AdhanSettings(s)
        Divider()
        StepperRow(
            stringResource(R.string.hub_set_hijri), signed(v.hijriOffsetDays), "hubset_hijri",
            onMinus = { update { s.setHijriOffset(v.hijriOffsetDays - 1) } }, onPlus = { update { s.setHijriOffset(v.hijriOffsetDays + 1) } },
        )
        Divider()
        SwitchRow(stringResource(R.string.hub_set_dua_voice), null, duaVoice, "hubset_dua_voice") { on -> s.setDuaVoice(on); duaVoice = on }
        if (duaVoice) {
            Label(stringResource(R.string.hub_set_dua_source))
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.hub_set_dua_bundled), duaSource == HubPhoneKeys.DUA_SOURCE_BUNDLED, "hubset_dua_bundled",
                    Modifier.weight(1f)) {
                    s.setDuaBundled(); HubSettingsStore.deleteCopy(context, HubPhoneKeys.FILE_DUA_AUDIO); duaSource = s.duaSource()
                }
                Chip(stringResource(R.string.hub_set_dua_tts), duaSource == HubPhoneKeys.DUA_SOURCE_TTS, "hubset_dua_tts", Modifier.weight(1f)) {
                    s.setDuaTts(); HubSettingsStore.deleteCopy(context, HubPhoneKeys.FILE_DUA_AUDIO); duaSource = s.duaSource()
                }
                Chip(stringResource(R.string.hub_set_dua_file), duaFile != null, "hubset_dua_file", Modifier.weight(1f)) {
                    pickAudio.launch("audio/*")
                }
            }
            duaFile?.let { DuaTrim(s, it) }
        }
    }

    // Pictures
    Group {
        PictureRow(
            stringResource(R.string.hub_set_logo), stringResource(R.string.hub_set_logo_hint),
            s.welcomeLogo(), HubPhoneKeys.FILE_WELCOME_LOGO, "hubset_logo",
        ) { path -> s.setWelcomeLogo(path) }
        Divider()
        PictureRow(
            stringResource(R.string.hub_set_car), stringResource(R.string.hub_set_car_hint),
            s.welcomeCar(), HubPhoneKeys.FILE_WELCOME_CAR, "hubset_car", mime = "video/*", pickLabel = R.string.hub_set_car_pick,
        ) { path -> s.setWelcomeCar(path) }
        Divider()
        PictureRow(
            stringResource(R.string.hub_set_photo), null,
            s.waitingPhoto(), HubPhoneKeys.FILE_WAITING_PHOTO, "hubset_photo",
        ) { path -> s.setWaitingPhoto(path) }
    }

    // Notification access for the music/navigation cards
    Group { ListenerRow() }
}

private fun signed(n: Int) = if (n > 0) "+$n" else n.toString()

private fun seconds(ms: Long) = String.format(Locale.US, "%.1f", ms / 1000f)

/**
 * Cut a clip out of a long recording (PLAN 8 #6): start and end in 0.5 s steps, end 0 = to the end of the file,
 * and a preview that plays exactly that part on the phone.
 */
@Composable
private fun DuaTrim(s: HubSettingsStore, path: String) {
    var start by remember(path) { mutableStateOf(s.duaTrimStartMs()) }
    var end by remember(path) { mutableStateOf(s.duaTrimEndMs()) }
    val toEnd = stringResource(R.string.hub_set_dua_to_end)
    fun save(newStart: Long, newEnd: Long) {
        s.setDuaTrim(newStart, newEnd); start = s.duaTrimStartMs(); end = s.duaTrimEndMs()
    }
    Divider()
    StepperRow(
        stringResource(R.string.hub_set_dua_start), seconds(start), "hubset_trim_start",
        onMinus = { save(start - STEP_MS, end) }, onPlus = { save(start + STEP_MS, end) },
    )
    StepperRow(
        stringResource(R.string.hub_set_dua_end), if (end == 0L) toEnd else seconds(end), "hubset_trim_end",
        onMinus = { save(start, if (end == 0L) 0L else end - STEP_MS) },
        onPlus = { save(start, if (end == 0L) start + 10 * STEP_MS else end + STEP_MS) },
    )
    PreviewRow(path, start, end)
}

private const val STEP_MS = 500L

@Composable
private fun PreviewRow(path: String, startMs: Long, endMs: Long) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player?.release(); player = null } }
    if (player != null && endMs > 0) {
        LaunchedEffect(player, endMs) {
            val p = player ?: return@LaunchedEffect
            while (true) {
                if (runCatching { p.currentPosition >= endMs }.getOrDefault(true)) {
                    p.release(); player = null; break
                }
                delay(50)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Chip(
            stringResource(if (player == null) R.string.hub_set_dua_preview else R.string.hub_set_dua_stop),
            player != null, "hubset_dua_preview", Modifier.weight(1f),
        ) {
            val current = player
            if (current != null) {
                current.release(); player = null
            } else {
                player = runCatching {
                    MediaPlayer().apply {
                        setDataSource(path)
                        prepare()
                        seekTo(startMs.toInt())
                        setOnCompletionListener { mp -> mp.release(); player = null }
                        start()
                    }
                }.getOrElse { failed(context); null }
            }
        }
    }
}

private val PRAYER_NAMES = mapOf(
    "fajr" to R.string.hub_prayer_fajr, "dhuhr" to R.string.hub_prayer_dhuhr, "asr" to R.string.hub_prayer_asr,
    "maghrib" to R.string.hub_prayer_maghrib, "isha" to R.string.hub_prayer_isha,
)
private val VOICE_NAMES = mapOf(
    HubPhoneKeys.ADHAN_REFAAT to R.string.hub_set_adhan_refaat, HubPhoneKeys.ADHAN_MENSHAWY to R.string.hub_set_adhan_menshawy,
    HubPhoneKeys.ADHAN_BEEP to R.string.hub_set_adhan_beep, HubPhoneKeys.ADHAN_OFF to R.string.hub_set_adhan_off,
)

/**
 * Adhan per prayer (PLAN 8 #9-10): a voice for each prayer with a play button, the Sharawi dua after the adhan,
 * and under "Advanced" an own recording for each bundled voice (empty = the bundled res/raw file).
 */
@Composable
private fun AdhanSettings(s: HubSettingsStore) {
    val context = LocalContext.current
    val preview = remember { SoundPreview(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    fun play(id: String, voice: String) {
        when (voice) {
            HubPhoneKeys.ADHAN_REFAAT -> preview.toggle(id, s.adhanFile(HubPhoneKeys.ADHAN_FILE_REFAAT), HubPhoneKeys.RAW_ADHAN_REFAAT)
            HubPhoneKeys.ADHAN_MENSHAWY -> preview.toggle(id, s.adhanFile(HubPhoneKeys.ADHAN_FILE_MENSHAWY), HubPhoneKeys.RAW_ADHAN_MENSHAWY)
            HubPhoneKeys.ADHAN_BEEP -> preview.beep()
        }
    }

    HubPhoneKeys.ADHAN_PRAYERS.forEach { prayer ->
        var voice by remember { mutableStateOf(s.adhanVoice(prayer)) }
        val id = "adhan_$prayer"
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(PRAYER_NAMES.getValue(prayer)), color = Dash.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (voice != HubPhoneKeys.ADHAN_OFF) {
                RoundButton(if (preview.playing == id) "■" else "▶", "hubset_${id}_play") { play(id, voice) }
            }
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HubPhoneKeys.ADHAN_VOICES.forEach { option ->
                Chip(stringResource(VOICE_NAMES.getValue(option)), voice == option, "hubset_${id}_$option", Modifier.weight(1f)) {
                    s.setAdhanVoice(prayer, option); voice = option
                    if (preview.playing == id) preview.stop()
                }
            }
        }
    }
    Divider()
    var duaAfter by remember { mutableStateOf(s.adhanDuaAfter()) }
    Row64 {
        Text(stringResource(R.string.hub_set_adhan_dua_after), color = Dash.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (duaAfter) {
            RoundButton(if (preview.playing == "adhan_dua") "■" else "▶", "hubset_adhan_dua_play") {
                preview.toggle("adhan_dua", s.adhanFile(HubPhoneKeys.ADHAN_DUA_FILE), HubPhoneKeys.RAW_ADHAN_DUA)
            }
            Spacer(Modifier.width(8.dp))
        }
        Switch(checked = duaAfter, onCheckedChange = { on -> s.setAdhanDuaAfter(on); duaAfter = on }, modifier = Modifier.testTag("hubset_adhan_dua_after"))
    }
    Divider()
    var advanced by remember { mutableStateOf(listOf(HubPhoneKeys.ADHAN_FILE_REFAAT, HubPhoneKeys.ADHAN_FILE_MENSHAWY, HubPhoneKeys.ADHAN_DUA_FILE).any { s.adhanFile(it).isNotEmpty() }) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { advanced = !advanced }.padding(horizontal = 16.dp).testTag("hubset_adhan_advanced"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.hub_set_adhan_advanced), color = Dash.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(if (advanced) "▴" else "▾", color = Dash.Muted, fontSize = 16.sp)
    }
    if (advanced) {
        listOf(
            Triple(HubPhoneKeys.ADHAN_FILE_REFAAT, HubPhoneKeys.FILE_ADHAN_REFAAT, R.string.hub_set_adhan_file_refaat),
            Triple(HubPhoneKeys.ADHAN_FILE_MENSHAWY, HubPhoneKeys.FILE_ADHAN_MENSHAWY, R.string.hub_set_adhan_file_menshawy),
            Triple(HubPhoneKeys.ADHAN_DUA_FILE, HubPhoneKeys.FILE_ADHAN_DUA, R.string.hub_set_adhan_file_dua),
        ).forEach { (key, fileName, label) ->
            AudioFileRow(stringResource(label), s.adhanFile(key), fileName, "hubset_${fileName}") { path ->
                s.setAdhanFile(key, path); preview.stop()
            }
        }
    }
}

/** Own recording that replaces a bundled one: shows "built in" or the picked file, with pick and remove. */
@Composable
private fun AudioFileRow(label: String, initialPath: String, fileName: String, tag: String, save: (String?) -> Unit) {
    val context = LocalContext.current
    var path by remember { mutableStateOf(initialPath) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val copied = HubSettingsStore.copyIn(context, uri, fileName)
            if (copied == null) failed(context) else { save(copied); path = copied }
        }
    }
    Row64 {
        Column(Modifier.weight(1f)) {
            Text(label, color = Dash.Text, fontSize = 15.sp)
            Text(
                if (path.isEmpty()) stringResource(R.string.hub_set_adhan_builtin) else stringResource(R.string.hub_set_dua_file),
                color = Dash.Muted, fontSize = 13.sp,
            )
        }
        if (path.isNotEmpty()) {
            TextButton(onClick = { HubSettingsStore.deleteCopy(context, fileName); save(null); path = "" },
                modifier = Modifier.testTag("${tag}_clear")) { Text(stringResource(R.string.hub_set_photo_clear), color = Dash.Amber) }
        }
        TextButton(onClick = { pick.launch("audio/*") }, modifier = Modifier.testTag("${tag}_pick")) {
            Text(stringResource(R.string.hub_set_dua_pick), color = Dash.Teal, fontWeight = FontWeight.Bold)
        }
    }
}

/** One sound at a time for the settings play buttons: an own file if set, else the bundled raw resource by name. */
private class SoundPreview(private val context: Context) {
    var playing by mutableStateOf<String?>(null)
        private set
    private var player: MediaPlayer? = null

    fun toggle(id: String, filePath: String, rawName: String) {
        val wasThis = playing == id
        stop()
        if (wasThis) return
        player = runCatching {
            if (filePath.isNotEmpty() && File(filePath).exists()) {
                MediaPlayer().apply { setDataSource(filePath); prepare() }
            } else {
                @Suppress("DiscouragedApi")
                val res = context.resources.getIdentifier(rawName, "raw", context.packageName)
                check(res != 0) { "missing $rawName" }
                checkNotNull(MediaPlayer.create(context, res))
            }
        }.getOrElse { failed(context); null }?.apply {
            setOnCompletionListener { stop() }
            start()
        }
        if (player != null) playing = id
    }

    /** Same sound the car side uses for "beep": the phone's default notification sound. */
    fun beep() {
        stop()
        player = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                setDataSource(context, uri)
                prepare()
            }
        }.getOrElse { failed(context); null }?.apply {
            setOnCompletionListener { stop() }
            start()
        }
    }

    fun stop() {
        player?.release(); player = null; playing = null
    }
}

/** Last fills with an edit button each, and "فوّلت دلوقتي"; both open [RefuelFlow] in a phone-sized dialog. */
@Composable
private fun FuelLog(theme: Int) {
    val context = LocalContext.current
    val ready = remember { HubServices.installed || runCatching { HubGraph.install(context) }.isSuccess }
    if (!ready) return
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val fills by HubServices.fuel.fills.collectAsState(initial = emptyList())
    var open by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FuelFill?>(null) }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()

    SectionTitle(stringResource(R.string.hub_set_fuel_log))
    Group {
        fills.sortedByDescending { it.atMs }.take(5).forEach { f ->
            Row64 {
                Column(Modifier.weight(1f)) {
                    val grade = Refuel.gradeOf(prefs, f.id)?.key ?: "—"
                    Text(
                        stringResource(
                            R.string.hub_set_fuel_row, dayLabel(f.atMs, today, zone), grade,
                            String.format(Locale.US, "%.1f", f.liters), String.format(Locale.US, "%.0f", f.priceEgp),
                        ) + if (f.full) " • " + stringResource(R.string.hub_set_fuel_row_full) else "",
                        color = Dash.Text, fontSize = 15.sp,
                    )
                }
                TextButton(onClick = { editing = f }, modifier = Modifier.testTag("hubset_fuel_edit_${f.id}")) {
                    Text(stringResource(R.string.hub_set_fuel_edit), color = Dash.Teal, fontWeight = FontWeight.Bold)
                }
            }
            Divider()
        }
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Chip(stringResource(R.string.hub_set_fuel_add), false, "hubset_fuel_add", Modifier.weight(1f)) { open = true }
        }
    }
    if (open || editing != null) {
        Dialog(onDismissRequest = { open = false; editing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            HubTheme(theme) {
                RefuelFlow(onDone = { open = false; editing = null }, edit = editing, dense = true)
            }
        }
    }
}

private val SPEEDO_NAMES = mapOf(
    SpeedoStyle.COCKPIT to R.string.hub_set_speedo_cockpit, SpeedoStyle.RACE to R.string.hub_set_speedo_race,
    SpeedoStyle.LUX to R.string.hub_set_speedo_lux, SpeedoStyle.HUD to R.string.hub_set_speedo_hud,
)

/** Big speedometer style with a live preview; the car also cycles styles when the gauge is tapped. */
@Composable
private fun SpeedoStylePicker(s: HubSettingsStore, theme: Int, limit: Int) {
    var style by remember { mutableStateOf(s.speedoStyle()) }
    Label(stringResource(R.string.hub_set_speedo_style))
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        HubTheme(theme) { StyledSpeedGauge(style, 72f, limit, 180.dp, Modifier.testTag("hubset_speedo_preview")) }
    }
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SpeedoStyle.entries.forEach { st ->
            Chip(stringResource(SPEEDO_NAMES.getValue(st)), style == st, "hubset_speedo_${st.key}", Modifier.weight(1f)) {
                s.setSpeedoStyle(st); style = st
            }
        }
    }
    var night by remember { mutableStateOf(s.gaugeNightDim()) }
    StepperRow(
        stringResource(R.string.hub_set_gauge_night), String.format(Locale.US, "%d%%", Math.round(night * 100)), "hubset_gauge_night",
        onMinus = { s.setGaugeNightDim(night - 0.05f); night = s.gaugeNightDim() },
        onPlus = { s.setGaugeNightDim(night + 0.05f); night = s.gaugeNightDim() },
    )
}

private fun failed(context: Context) =
    Toast.makeText(context, context.getString(R.string.hub_set_pick_failed), Toast.LENGTH_SHORT).show()

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = Dash.Teal, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(shape).background(Dash.Tile).border(1.dp, Dash.TileBorder, shape),
        content = content,
    )
}

@Composable
internal fun Divider() = HorizontalDivider(color = Dash.TileBorder, modifier = Modifier.padding(horizontal = 16.dp))

@Composable
internal fun Label(text: String) {
    Text(text, color = Dash.Text, fontSize = 16.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
private fun Row64(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
internal fun SwitchRow(label: String, supporting: String?, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Dash.Text, fontSize = 16.sp)
            if (supporting != null) Text(supporting, color = Dash.Muted, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}

@Composable
internal fun StepperRow(label: String, value: String, tag: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row64 {
        Text(label, color = Dash.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        RoundButton("−", "${tag}_minus", onMinus)
        Text(
            value, color = Dash.Teal, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp).testTag("${tag}_value"),
        )
        RoundButton("+", "${tag}_plus", onPlus)
    }
}

@Composable
private fun RoundButton(text: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Dash.Track).clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Dash.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun Chip(text: String, selected: Boolean, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.heightIn(min = 44.dp).clip(shape)
            .background(if (selected) Dash.GlowTeal else Color.Transparent)
            .border(1.dp, if (selected) Dash.Teal else Dash.TileBorder, shape)
            .clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (selected) Dash.Teal else Dash.Muted, fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** A small slice of the car screen in the picked colours: gauge + two tiles. */
@Composable
private fun ThemePreview(theme: Int, limit: Int) {
    HubTheme(theme) {
        val shape = RoundedCornerShape(14.dp)
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(120.dp).clip(shape).background(Hub.colors.background)
                .border(1.dp, Hub.colors.cardBorder, shape).padding(10.dp).testTag("hubset_theme_preview"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpeedGauge(speedKmh = 72f, limitKmh = limit, size = 100.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Swatch(Hub.colors.aaTile, "Android Auto")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(Hub.colors.accent1))
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(Hub.colors.accent2))
                }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, text: String) {
    Box(
        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(color),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun OwnerField(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    Column(Modifier.padding(16.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                text = new.take(HubSettingsStore.MAX_NAME)
                onSave(text)
            },
            label = { Text(stringResource(R.string.hub_set_owner)) },
            supportingText = { Text(stringResource(R.string.hub_set_owner_hint), color = Dash.Muted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("hubset_owner"),
        )
    }
}

/** Pick / preview / remove a picture that is copied into filesDir/hub/[fileName]. */
@Composable
private fun PictureRow(
    label: String, hint: String?, initialPath: String, fileName: String, tag: String,
    mime: String = "image/*", pickLabel: Int = R.string.hub_set_photo_pick, save: (String?) -> Unit,
) {
    val context = LocalContext.current
    var path by remember { mutableStateOf(initialPath) }
    var version by remember { mutableStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val copied = HubSettingsStore.copyIn(context, uri, fileName)
            if (copied == null) failed(context) else { save(copied); path = copied; version++ }
        }
    }
    val thumb = remember(path, version) { if (mime.startsWith("video")) loadVideoThumb(path) else loadThumb(path) }
    Row64 {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Dash.Track),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) Image(thumb, null, Modifier.size(56.dp), contentScale = ContentScale.Crop)
            else Text("🖼", fontSize = 22.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Dash.Text, fontSize = 16.sp)
            Text(hint ?: if (thumb == null) stringResource(R.string.hub_set_photo_none) else "", color = Dash.Muted, fontSize = 13.sp)
        }
        if (thumb != null) {
            TextButton(onClick = {
                HubSettingsStore.deleteCopy(context, fileName); save(null); path = ""
            }, modifier = Modifier.testTag("${tag}_clear")) { Text(stringResource(R.string.hub_set_photo_clear), color = Dash.Amber) }
        }
        TextButton(onClick = { pick.launch(mime) }, modifier = Modifier.testTag("${tag}_pick")) {
            Text(stringResource(pickLabel), color = Dash.Teal, fontWeight = FontWeight.Bold)
        }
    }
}

/** First frame of a video, small. */
private fun loadVideoThumb(path: String): ImageBitmap? {
    if (path.isEmpty() || !File(path).isFile) return null
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(path)
        r.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)?.asImageBitmap()
    } catch (e: RuntimeException) {
        null
    } finally {
        runCatching { r.release() }
    }
}

private fun loadThumb(path: String): ImageBitmap? {
    if (path.isEmpty() || !File(path).isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 160 && bounds.outHeight / (sample * 2) >= 160) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()
}

/** Status of notification access for the Hub's music/navigation cards; tap opens the system page. */
@Composable
private fun ListenerRow() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(listenerAllowed(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                allowed = listenerAllowed(context)
                if (allowed) NotificationAccess.rebind(context) // picks up music and Maps right after the user allows it
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable {
            context.startActivity(NotificationAccess.settingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.padding(horizontal = 16.dp, vertical = 8.dp).testTag("hubset_listener"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.hub_set_listener), color = Dash.Text, fontSize = 16.sp)
            Text(
                stringResource(if (allowed) R.string.hub_set_listener_on else R.string.hub_set_listener_off),
                color = if (allowed) Dash.Teal else Dash.Amber, fontSize = 13.sp,
            )
        }
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (allowed) Dash.Teal else Dash.Amber))
    }
}

private fun listenerAllowed(context: Context): Boolean =
    NotificationAccess.isGranted(context)

/**
 * One Android Auto choice stored as a string preference (WS3: bar side, split side, keyboard). The car picks it
 * up at once; [options] are (stored key, label) pairs and [current] the stored key.
 */
@Composable
private fun PrefChoice(label: Int, pref: String, current: String, tagPrefix: String, options: List<Pair<String, Int>>) {
    val context = LocalContext.current
    val prefs = remember(context) { androidx.preference.PreferenceManager.getDefaultSharedPreferences(context) }
    var chosen by remember(current) { mutableStateOf(current) }
    Label(stringResource(label))
    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, res) ->
            Chip(stringResource(res), chosen == key, "${tagPrefix}_$key", Modifier.weight(1f)) {
                prefs.edit().putString(pref, key).apply()
                chosen = key
            }
        }
    }
}

/** Bar corner (PLAN §8 row 25), split side and keyboard (row 29): applied on the car without a restart. */
@Composable
private fun AaChoices(layout: HubSettings.AaLayout) {
    val context = LocalContext.current
    val prefs = remember(context) { androidx.preference.PreferenceManager.getDefaultSharedPreferences(context) }
    when (layout) {
        HubSettings.AaLayout.FULL_BAR -> PrefChoice(
            R.string.hub_set_aa_bar_side, AaBarSide.PREF, AaBarSide.read(prefs).key, "hubset_bar",
            listOf(AaBarSide.RIGHT.key to R.string.hub_set_aa_bar_right, AaBarSide.LEFT.key to R.string.hub_set_aa_bar_left),
        )
        HubSettings.AaLayout.SPLIT -> PrefChoice(
            R.string.hub_set_aa_split_side, AaSplitSide.PREF, AaSplitSide.read(prefs).key, "hubset_split",
            listOf(
                AaSplitSide.AA_LEFT.key to R.string.hub_set_aa_split_aa_left,
                AaSplitSide.AA_RIGHT.key to R.string.hub_set_aa_split_aa_right,
            ),
        )
        HubSettings.AaLayout.PLAIN -> Unit
    }
    PrefChoice(
        R.string.hub_set_aa_keyboard, AaKeyboard.PREF, AaKeyboard.read(prefs).key, "hubset_keyboard",
        listOf(AaKeyboard.ALWAYS.key to R.string.hub_set_aa_keyboard_always, AaKeyboard.PARKED.key to R.string.hub_set_aa_keyboard_parked),
    )
}
