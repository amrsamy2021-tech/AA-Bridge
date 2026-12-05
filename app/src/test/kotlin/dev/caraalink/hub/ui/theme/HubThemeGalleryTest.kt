package dev.caraalink.hub.ui.theme

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.caraalink.hub.ui.LocalHubTicks
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One golden per theme with every "Night cockpit" piece (PLAN §9), so the shared look is reviewed in one place. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class HubThemeGalleryTest(private val theme: Int) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "theme{0}")
        fun params(): List<Array<Any>> = listOf(arrayOf<Any>(0), arrayOf<Any>(1), arrayOf<Any>(2))
    }

    @get:Rule val compose = createComposeRule()

    @Test fun gallery() {
        compose.setContent {
            CompositionLocalProvider(LocalHubTicks provides false) {
                HubTheme(theme) {
                    Box(Modifier.size(1280.dp, 720.dp).testTag("gallery")) {
                        HubBackground(Modifier.fillMaxSize())
                        Row(Modifier.padding(28.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                HubGlass(Modifier.size(330.dp)) { SpeedGauge(72f, 90, 310.dp, Modifier.align(Alignment.Center)) }
                                HubGlass(Modifier.size(330.dp, 300.dp), hot = HubThemes.TilePrayer) {
                                    CompassDial(136.1, 240.dp, Modifier.align(Alignment.Center))
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                HubGlass(Modifier.size(330.dp)) { SpeedGauge(120f, 90, 310.dp, Modifier.align(Alignment.Center)) }
                                Text("7:04", style = Hub.type.clock.numerals().glow(Hub.colors.accent2.copy(alpha = 0.3f)))
                                Text("47.3", style = Hub.type.number.numerals())
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    HubGlyph.entries.zip(listOf(HubThemes.TileTrips, HubThemes.TilePrayer, HubThemes.TileVideo, HubThemes.TileMaint, HubThemes.TileFuel, Hub.colors.aaTile))
                                        .forEach { (g, col) -> HubChip(g, col) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    listOf(HubIcons.Route, HubIcons.Mosque, HubIcons.Play, HubIcons.Wrench, HubIcons.Fuel, HubIcons.Aa, HubIcons.Bell,
                                        HubIcons.Lock, HubIcons.Pin, HubIcons.Home, HubIcons.Gauge, HubIcons.Flag).forEach { HubIcon(it) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    listOf(HubIcons.Timer, HubIcons.Music, HubIcons.Pause, HubIcons.Next, HubIcons.Turn, HubIcons.Cloud, HubIcons.Sun,
                                        HubIcons.PartlyCloudy, HubIcons.Rain, HubIcons.Link, HubIcons.Cal, HubIcons.Kaaba, HubIcons.Battery).forEach { HubIcon(it) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Tile(HubGlyph.TRIPS, "رحلاتي", HubThemes.TileTrips, {}, Modifier.size(160.dp, 116.dp))
                                    BackButton({})
                                    LiveDot()
                                }
                                Pill(accent = HubThemes.TilePrayer) { Text("المغرب 4:57 م", style = Hub.type.body, color = Hub.colors.textStrong) }
                                HubPrimaryButton({}, Hub.colors.aaTile, Modifier.width(420.dp).height(100.dp)) {
                                    Text("Android Auto", style = Hub.type.heading, color = Hub.colors.textStrong)
                                    HubGlyphIcon(HubGlyph.AA)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("gallery").captureRoboImage("src/test/screenshots/theme/gallery_${listOf("blue", "green", "purple")[theme]}.png")
    }
}
