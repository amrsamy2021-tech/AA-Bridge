package dev.caraalink.hub.ui.eq

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.hub.audio.eq.HubEq
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.ui.theme.Hub
import dev.caraalink.hub.ui.theme.HubBackground
import dev.caraalink.hub.ui.theme.hubClickable

/**
 * The car equalizer as a full-screen sheet over whatever the car shows (Hub screen or Android Auto), so it
 * needs no Hub route. Any screen opens it with [EqButton] or [open]; the host draws it with [EqSheetHost].
 */
object EqSheet {
    var isOpen by mutableStateOf(false)
        private set

    fun open() { isOpen = true }
    fun close() { isOpen = false }
}

/** Draw last in a full-screen Box (HubRoot does; the AA overlay can too). */
@Composable
fun BoxScope.EqSheetHost() {
    if (!EqSheet.isOpen) return
    val editor = rememberEqEditor()
    val status by HubEq.status.collectAsState()
    val speed = if (HubServices.installed) HubServices.drive.state.collectAsState().value.speedKmh else null
    Box(
        Modifier.matchParentSize()
            // Taps stay on the sheet; nothing underneath (e.g. the Android Auto map) gets them.
            .pointerInput(Unit) { detectTapGestures { } }
            .testTag("eq_sheet"),
    ) {
        HubBackground(Modifier.matchParentSize())
        EqPanel(
            editor.settings, editor::update, status, speed, onBack = EqSheet::close, wide = true,
            modifier = Modifier.fillMaxSize().padding(start = 30.dp, end = 30.dp, top = 24.dp, bottom = 26.dp),
        )
    }
}

/** Small "الإكوالايزر" pill for a status bar or sidebar; opens the [EqSheet]. */
@Composable
fun EqButton(modifier: Modifier = Modifier, height: Dp = 32.dp, showLabel: Boolean = true) {
    val c = Hub.colors
    Row(
        modifier.height(height).clip(RoundedCornerShape(height / 2)).background(Color.White.copy(alpha = 0.07f))
            .hubClickable { EqSheet.open() }.padding(horizontal = 12.dp).testTag("eq_open"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EqGlyph(c.accent2, size = height * 0.55f)
        if (showLabel) Text(stringResource(R.string.hub_eq_open), style = Hub.type.caption.copy(fontWeight = FontWeight.Bold), color = c.text)
    }
}
