package dev.caraalink.hub.preview

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.caraalink.R
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.ui.HubRoot
import dev.caraalink.settings.AppSettings

/**
 * The car's Hub in a phone window (landscape), for trying screens without a car.
 * The switch in the corner flips between the prototype's sample data and the live modules.
 */
class HubPreviewActivity : ComponentActivity() {

    private val nav by lazy {
        HubBackStack(onOpenAndroidAuto = {
            runOnUiThread { Toast.makeText(this, R.string.hub_tile_aa, Toast.LENGTH_SHORT).show() }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startLive = intent.getBooleanExtra(EXTRA_LIVE, false)
        setContent {
            var live by remember { mutableStateOf(startLive) }
            // Swap data before the screens read it; key() rebuilds them on the new sources.
            if (live) HubGraph.install(applicationContext) else HubGraph.installFakes()
            BackHandler { if (!nav.back()) finish() }
            Box(Modifier.fillMaxSize()) {
                key(live) { HubRoot(nav, settings = AppSettings.hub(applicationContext)) }
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(if (live) R.string.hub_preview_live else R.string.hub_preview_fake),
                        color = Color.White, fontSize = 12.sp,
                    )
                    Switch(checked = live, onCheckedChange = { live = it }, modifier = Modifier.testTag("preview_live"))
                }
            }
        }
    }

    companion object {
        const val EXTRA_LIVE = "live"
    }
}
