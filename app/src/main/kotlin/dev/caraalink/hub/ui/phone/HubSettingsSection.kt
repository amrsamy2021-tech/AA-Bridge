package dev.caraalink.hub.ui.phone

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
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
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.hub.ui.theme.SpeedGauge
import dev.caraalink.ui.theme.Dash
import java.io.File
import java.util.Locale

/**
 * Phone-side Hub settings, shown inside the app's Settings screen (one call in ui/SettingsScreen.kt).
 * Everything writes through [HubSettingsStore]; the car screen reads it the next time the Hub shows.
 * When the Hub is off, only the on/off switch is shown and the app behaves like v1.3.0.
 */
@Composable
fun HubSettingsSection(store: HubSettingsStore? = null) {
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
        Divider()
        StepperRow(
            stringResource(R.string.hub_set_fuel_price), String.format(Locale.US, "%.2f", v.fuelPriceEgpPerL), "hubset_fuel",
            onMinus = { update { s.setFuelPrice(v.fuelPriceEgpPerL - 0.25f) } }, onPlus = { update { s.setFuelPrice(v.fuelPriceEgpPerL + 0.25f) } },
        )
    }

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

private fun failed(context: Context) =
    Toast.makeText(context, context.getString(R.string.hub_set_pick_failed), Toast.LENGTH_SHORT).show()

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = Dash.Teal, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(shape).background(Dash.Tile).border(1.dp, Dash.TileBorder, shape),
        content = content,
    )
}

@Composable
private fun Divider() = HorizontalDivider(color = Dash.TileBorder, modifier = Modifier.padding(horizontal = 16.dp))

@Composable
private fun Label(text: String) {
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
private fun SwitchRow(label: String, supporting: String?, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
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
private fun StepperRow(label: String, value: String, tag: String, onMinus: () -> Unit, onPlus: () -> Unit) {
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
private fun Chip(text: String, selected: Boolean, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) allowed = listenerAllowed(context) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
