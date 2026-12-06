package dev.caraalink.hub.ui.phone

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import dev.caraalink.R
import dev.caraalink.hub.travel.Place
import dev.caraalink.hub.travel.TravelPrefs
import dev.caraalink.hub.travel.TravelServices
import dev.caraalink.hub.travel.TravelState
import dev.caraalink.ui.theme.Dash
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Phone side of travel mode: when it turns on by itself, the travel dua, tank and consumption used for the
 * fuel plan, and starting (or ending) a trip to any place typed here. [liveData] = the Hub's live sources exist.
 */
@Composable
internal fun TravelSettingsGroup(liveData: Boolean) {
    val ctx = LocalContext.current
    val prefs = remember { TravelPrefs(PreferenceManager.getDefaultSharedPreferences(ctx)) }
    var cfg by remember { mutableStateOf(prefs.config()) }
    fun update(write: TravelPrefs.() -> Unit) { prefs.write(); cfg = prefs.config() }

    SectionTitle(stringResource(R.string.hub_tr_set_title))
    Group {
        SwitchRow(stringResource(R.string.hub_tr_set_auto), stringResource(R.string.hub_tr_set_auto_hint), cfg.autoStart, "hubset_travel_auto") {
            update { setAutoStart(it) }
        }
        Divider()
        StepperRow(
            stringResource(R.string.hub_tr_set_auto_km), stringResource(R.string.hub_tr_value_km, cfg.autoKm.toString()), "hubset_travel_km",
            onMinus = { update { setAutoKm(cfg.autoKm - 10) } }, onPlus = { update { setAutoKm(cfg.autoKm + 10) } },
        )
        Divider()
        SwitchRow(stringResource(R.string.hub_tr_set_dua), null, cfg.autoDua, "hubset_travel_dua") { update { setAutoDua(it) } }
        Divider()
        StepperRow(
            stringResource(R.string.hub_tr_set_tank), stringResource(R.string.hub_tr_value_l, cfg.tankLiters.toInt().toString()), "hubset_travel_tank",
            onMinus = { update { setTank(cfg.tankLiters.toInt() - 1) } }, onPlus = { update { setTank(cfg.tankLiters.toInt() + 1) } },
        )
        Divider()
        StepperRow(
            stringResource(R.string.hub_tr_set_reserve), stringResource(R.string.hub_tr_value_pct, cfg.reservePercent.toString()), "hubset_travel_reserve",
            onMinus = { update { setReserve(cfg.reservePercent - 5) } }, onPlus = { update { setReserve(cfg.reservePercent + 5) } },
        )
        Divider()
        StepperRow(
            stringResource(R.string.hub_tr_set_l100),
            stringResource(R.string.hub_tr_value_l100, String.format(Locale.US, "%.1f", cfg.fallbackLitersPer100)), "hubset_travel_l100",
            onMinus = { update { setFallbackL100(cfg.fallbackLitersPer100 - 0.5f) } },
            onPlus = { update { setFallbackL100(cfg.fallbackLitersPer100 + 0.5f) } },
        )
        Text(
            stringResource(R.string.hub_tr_set_l100_hint), color = Dash.Muted, fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
        if (liveData) {
            Divider()
            TripStarter()
        }
    }
}

/** Type a place, pick one of the Geocoder's answers, and the car switches to travel mode for it. */
@Composable
private fun TripStarter() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = remember { TravelServices.source(ctx) }
    val state by source.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(null) }
    fun search() = scope.launch { results = TravelServices.search(ctx, query) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it.take(80) },
            label = { Text(stringResource(R.string.hub_tr_set_search)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth().testTag("hubset_travel_query"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.hub_tr_set_search_go), false, "hubset_travel_search", Modifier.weight(1f)) { search() }
            if (state is TravelState.Active) {
                Chip(stringResource(R.string.hub_tr_set_end), false, "hubset_travel_end", Modifier.weight(1f)) { source.end() }
            }
        }
        results?.let { list ->
            if (list.isEmpty()) Text(stringResource(R.string.hub_tr_set_none), color = Dash.Muted, fontSize = 13.sp)
            list.forEachIndexed { i, p ->
                Chip(p.name, false, "hubset_travel_result_$i", Modifier.fillMaxWidth()) {
                    source.start(p)
                    results = null
                    Toast.makeText(ctx, ctx.getString(R.string.hub_tr_set_started, p.name), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
