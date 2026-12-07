package dev.caraalink.hub.ui.phone

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.core.Hazard
import dev.caraalink.hub.core.HazardKind
import dev.caraalink.hub.core.HazardSource
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.modules.RoadModule
import dev.caraalink.hub.modules.StoreModule
import dev.caraalink.hub.road.BumpLearner
import dev.caraalink.hub.road.Gpx
import dev.caraalink.hub.road.RoadClass
import dev.caraalink.hub.road.RoadPrefs
import dev.caraalink.hub.road.RoadRefreshWorker
import dev.caraalink.hub.road.RoadRepository
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Phone side of road safety (WS7, FEATURES-v3 F8–F10, agreed with Amr): the switches, the warning distance,
 * «حدّث دلوقتي» with the last update and counts, the weekly Wi-Fi + charging update, GPX import, the user's own
 * cameras and learned bumps (edit / delete), and default limits per road type.
 * [liveData] = false (screenshot tests) shows the switches only, without the database.
 */
@Composable
internal fun RoadSettingsGroup(liveData: Boolean) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    var v by remember { mutableStateOf(HubSettings.read(prefs)) }
    var voice by remember { mutableStateOf(RoadPrefs.voice(prefs)) }
    fun set(write: SharedPreferences.Editor.() -> Unit) { prefs.edit().apply(write).apply(); v = HubSettings.read(prefs) }

    SectionTitle(stringResource(R.string.hub_set_road))
    Group {
        SwitchRow(stringResource(R.string.hub_set_road_cameras), stringResource(R.string.hub_set_road_cameras_sub), v.camerasOn, "hubset_road_cameras") { on ->
            set { putBoolean(HubSettings.CAMERAS_ON, on) }
        }
        if (v.camerasOn) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.hub_set_road_warn), color = Dash.Text, fontSize = 15.sp)
                RoadPrefs.WARN_CHOICES_M.forEach { m ->
                    Chip(stringResource(R.string.hub_set_road_warn_m, m.toString()), v.cameraWarnM == m, "hubset_road_warn_$m", Modifier.weight(1f)) {
                        set { putInt(HubSettings.CAMERA_WARN_M, m) }
                    }
                }
            }
        }
        if (v.camerasOn) {
            Divider()
            // Car test 4: «التزم بحدّي» on the over-speed card turns this off; here it can be turned back on.
            SwitchRow(stringResource(R.string.hub_set_road_limit_road), stringResource(R.string.hub_set_road_limit_road_sub),
                v.speedLimitFromRoad, "hubset_road_limit_road") { on -> set { putBoolean(HubSettings.SPEED_LIMIT_FROM_ROAD, on) } }
        }
        Divider()
        SwitchRow(stringResource(R.string.hub_set_road_voice), stringResource(R.string.hub_set_road_voice_sub), voice, "hubset_road_voice") { on ->
            RoadPrefs.setVoice(prefs, on); voice = on
        }
        Divider()
        SwitchRow(stringResource(R.string.hub_set_road_bumps), stringResource(R.string.hub_set_road_bumps_sub), v.bumpsOn, "hubset_road_bumps") { on ->
            set { putBoolean(HubSettings.BUMPS_ON, on) }
        }
        Divider()
        SwitchRow(stringResource(R.string.hub_set_road_fatigue), stringResource(R.string.hub_set_road_fatigue_sub), v.fatigueOn, "hubset_road_fatigue") { on ->
            set { putBoolean(HubSettings.FATIGUE_ON, on) }
        }
    }
    if (liveData) RoadDataGroup(prefs, v.roadAutoRefresh) { on ->
        set { putBoolean(HubSettings.ROAD_AUTO_REFRESH, on) }
        RoadRefreshWorker.schedule(context, on)
    }
    RoadLimitsGroup(prefs)
}

@Composable
private fun RoadDataGroup(prefs: SharedPreferences, autoRefresh: Boolean, onAutoRefresh: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { RoadModule.repository(context) }
    val status by repo.status.collectAsState()
    val running by remember { RoadRefreshWorker.nowRunning(context) }.collectAsState(initial = false)
    var mineOpen by remember { mutableStateOf(false) }
    val pickGpx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch { importGpx(context, repo, uri) }
    }

    SectionTitle(stringResource(R.string.hub_set_road_data))
    Group {
        Column(Modifier.fillMaxWidth().padding(16.dp).testTag("hubset_road_status"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val last = status.lastRefreshMs
            Text(
                if (last == null) stringResource(R.string.hub_set_road_never)
                else stringResource(R.string.hub_set_road_last, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last))),
                color = Dash.Text, fontSize = 16.sp,
            )
            Text(
                stringResource(R.string.hub_set_road_counts, status.tiles, status.osmCameras, status.userCameras, status.bumps),
                color = Dash.Muted, fontSize = 13.sp,
            )
            if (status.failedTiles > 0) Text(stringResource(R.string.hub_set_road_failed, status.failedTiles), color = Dash.Amber, fontSize = 13.sp)
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val busy = running || status.refreshing
            Chip(
                stringResource(if (busy) R.string.hub_set_road_updating else R.string.hub_set_road_update_now), busy,
                "hubset_road_update", Modifier.weight(1f),
            ) { if (!busy) RoadRefreshWorker.refreshNow(context) }
            Chip(stringResource(R.string.hub_set_road_import), false, "hubset_road_import", Modifier.weight(1f)) {
                pickGpx.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "application/octet-stream"))
            }
        }
        Divider()
        SwitchRow(stringResource(R.string.hub_set_road_auto), stringResource(R.string.hub_set_road_auto_sub), autoRefresh, "hubset_road_auto", onAutoRefresh)
        Divider()
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Chip(stringResource(R.string.hub_set_road_mine) + " (${status.userCameras + status.bumps})", false, "hubset_road_mine", Modifier.weight(1f)) {
                mineOpen = true
            }
        }
    }
    if (mineOpen) MyHazardsDialog { mineOpen = false }
}

/** The user's own cameras (limit editable) and the bumps the car learned, each with «امسح». */
@Composable
private fun MyHazardsDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hazards = remember { StoreModule.create(context).hazards }
    val all by remember { hazards.all }.collectAsState(initial = emptyList())
    val mine = all.filter { (it.kind == HazardKind.CAMERA && it.source == HazardSource.USER) || BumpLearner.isConfirmed(it) }
        .sortedByDescending { it.createdMs }

    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Dash.Background).padding(vertical = 12.dp)) {
            SectionTitle(stringResource(R.string.hub_set_road_mine))
            if (mine.isEmpty()) {
                Text(stringResource(R.string.hub_set_road_mine_empty), color = Dash.Muted, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
            }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(mine, key = { it.id }) { h ->
                    HazardRow(
                        h,
                        onLimit = { kmh -> scope.launch { hazards.upsert(h.copy(limitKmh = kmh)) } },
                        onDelete = { scope.launch { hazards.delete(h.id) } },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Chip(stringResource(R.string.hub_set_road_close), false, "hubset_road_mine_close", Modifier.weight(1f), onClose)
            }
        }
    }
}

@Composable
private fun HazardRow(h: Hazard, onLimit: (Int?) -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val camera = h.kind == HazardKind.CAMERA
        Column(Modifier.weight(1f)) {
            Text(
                if (camera) stringResource(R.string.hub_set_road_camera_row, h.limitKmh?.let { "$it" } ?: stringResource(R.string.hub_set_road_no_limit))
                else stringResource(R.string.hub_set_road_bump_row, h.confirmations.toString()),
                color = Dash.Text, fontSize = 15.sp,
            )
            Text(h.note ?: DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(h.createdMs)), color = Dash.Muted, fontSize = 12.sp, maxLines = 1)
        }
        if (camera) {
            // −10 / +10; under 20 means "no limit known".
            SmallRound("−") { onLimit(((h.limitKmh ?: 60) - 10).takeIf { it >= RoadPrefs.LIMIT_RANGE.first }) }
            SmallRound("+") { onLimit(((h.limitKmh ?: 50) + 10).coerceAtMost(RoadPrefs.LIMIT_RANGE.last)) }
        }
        Chip(stringResource(R.string.hub_set_road_delete), false, "hubset_road_delete_${h.id}", onClick = onDelete)
    }
}

/** Default limit per road type, for roads whose map entry has no `maxspeed`. */
@Composable
private fun RoadLimitsGroup(prefs: SharedPreferences) {
    var open by remember { mutableStateOf(false) }
    var limits by remember { mutableStateOf(RoadClass.entries.associateWith { RoadPrefs.defaultLimit(prefs, it) }) }
    Group {
        SwitchRow(stringResource(R.string.hub_set_road_limits), stringResource(R.string.hub_set_road_limits_sub), open, "hubset_road_limits") { open = it }
        if (open) RoadClass.entries.forEach { c ->
            Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(classLabel(c)), color = Dash.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                fun change(d: Int) {
                    RoadPrefs.setDefaultLimit(prefs, c, limits.getValue(c) + d)
                    limits = limits + (c to RoadPrefs.defaultLimit(prefs, c))
                }
                SmallRound("−") { change(-10) }
                Text(
                    limits.getValue(c).toString(), color = Dash.Teal, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, // fixed width: the − buttons line up for 2- and 3-digit limits
                    modifier = Modifier.width(56.dp).testTag("hubset_road_limit_${c.name.lowercase()}"),
                )
                SmallRound("+") { change(10) }
            }
        }
    }
}

@Composable
private fun SmallRound(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Dash.Track).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Dash.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

private fun classLabel(c: RoadClass) = when (c) {
    RoadClass.MOTORWAY -> R.string.hub_set_road_class_motorway
    RoadClass.TRUNK -> R.string.hub_set_road_class_trunk
    RoadClass.PRIMARY -> R.string.hub_set_road_class_primary
    RoadClass.SECONDARY -> R.string.hub_set_road_class_secondary
    RoadClass.TERTIARY -> R.string.hub_set_road_class_tertiary
    RoadClass.LINK -> R.string.hub_set_road_class_link
    RoadClass.URBAN -> R.string.hub_set_road_class_urban
}

private suspend fun importGpx(context: Context, repo: RoadRepository, uri: Uri) {
    val points = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.openInputStream(uri)?.use(Gpx::readWaypoints) }.getOrNull().orEmpty()
    }
    val added = repo.importGpx(points)
    Toast.makeText(context, context.getString(R.string.hub_set_road_imported, added), Toast.LENGTH_SHORT).show()
}
