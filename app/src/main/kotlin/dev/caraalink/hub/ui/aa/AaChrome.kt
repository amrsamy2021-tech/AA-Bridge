package dev.caraalink.hub.ui.aa

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.eq.EqSheetHost
import dev.caraalink.hub.ui.speedo.OverSpeedWarning
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.hub.ui.theme.hubCanvasScale
import java.time.Clock

/** What the Hub's Home button around Android Auto does. CarSession sets it; null leaves the button inert. */
object AaHubHooks {
    @Volatile var onHome: (() -> Unit)? = null
}

/**
 * Puts the Hub's bar or sidebar around Android Auto's video on the car screen. AaCarPresentation hands over
 * its root and the view that shows AA; everything Hub-specific lives here.
 */
object AaChrome {

    /**
     * Places [aaArea] in [root] for [layout] on a [carWidth]x[carHeight] screen and adds the Hub view on top or
     * beside it. Returns the [ComposeHost] the caller starts and stops with its window, or null for PLAIN
     * (then [aaArea] fills [root] exactly as in v1.3.0).
     */
    fun install(
        root: FrameLayout,
        aaArea: View,
        layout: AaLayout,
        settings: HubSettings.Values,
        carWidth: Int,
        carHeight: Int,
        onHome: () -> Unit,
        clock: Clock = Clock.systemDefaultZone(),
        ticking: Boolean = true,
    ): ComposeHost? {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        if (layout == AaLayout.PLAIN) {
            root.addView(aaArea, FrameLayout.LayoutParams(match, match))
            return null
        }
        if (!HubServices.installed) HubGraph.install(root.context)
        val host = ComposeHost()
        val density = Density(hubCanvasScale(carWidth, carHeight), 1f)
        // The car screen's left is Android Auto's side in both languages, as in the prototype.
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val hub = ComposeView(root.context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            tag = TAG_HUB_VIEW
        }
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(root.context)
        // A switch restarts Android Auto: ignore taps while one is going (PLAN §8 row 26).
        val onSwitch = { if (AaSwitch.tryBegin(System.currentTimeMillis())) AaLayouts.save(prefs, AaLayouts.other(layout)) }
        if (layout == AaLayout.SPLIT) {
            val aaWidth = AaLayouts.splitAaWidth(carWidth)
            root.addView(aaArea, FrameLayout.LayoutParams(aaWidth, match, Gravity.START or Gravity.TOP))
            hub.setContent { Themed(settings, density, clock, ticking) { HubSidebar(onHome, onSwitchLayout = onSwitch) } }
            root.addView(hub, FrameLayout.LayoutParams(carWidth - aaWidth, match, Gravity.END or Gravity.TOP))
        } else {
            root.addView(aaArea, FrameLayout.LayoutParams(match, match))
            // Side and collapsed state live here so the car-side buttons (and the phone) move the bar at once,
            // without restarting Android Auto (PLAN §8 rows 25-26).
            val side = androidx.compose.runtime.mutableStateOf(AaBarSide.read(prefs))
            val collapsed = androidx.compose.runtime.mutableStateOf(prefs.getBoolean(AaBarSide.PREF_COLLAPSED, false))
            hub.setContent {
                Themed(settings, density, clock, ticking) {
                    HubBarChrome(
                        onHome = onHome, side = side.value, collapsed = collapsed.value, onSwitchLayout = onSwitch,
                        onFlip = { prefs.edit().putString(AaBarSide.PREF, side.value.other().key).apply() },
                        onCollapse = { c -> prefs.edit().putBoolean(AaBarSide.PREF_COLLAPSED, c).apply() },
                    )
                }
            }
            // Only as big as the bar (plus room for its shadow): a touch anywhere else goes straight to AA,
            // and a touch on the shadow margin finds nothing to hit in Compose and falls through to AA too.
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            fun gravity(s: AaBarSide) = (if (s == AaBarSide.RIGHT) Gravity.RIGHT else Gravity.LEFT) or Gravity.TOP
            root.addView(hub, FrameLayout.LayoutParams(wrap, wrap, gravity(side.value)))
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
                hub.post {
                    when (key) {
                        AaBarSide.PREF -> {
                            side.value = AaBarSide.read(p)
                            (hub.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                                lp.gravity = gravity(side.value)
                                hub.layoutParams = lp
                            }
                        }
                        AaBarSide.PREF_COLLAPSED -> collapsed.value = p.getBoolean(AaBarSide.PREF_COLLAPSED, false)
                    }
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener) // the host keeps the listener alive
            host.onDestroy = { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        // Over-speed warning (WS4, PLAN §8 row 22), the equalizer sheet (row 28) and the "switching" overlay over the whole car screen, on top of
        // AA and the bar/sidebar. Full size, but Compose only claims touches on the warning card (and the overlay
        // while a switch runs), so everything else still reaches AA.
        val warning = ComposeView(root.context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            tag = TAG_WARNING_VIEW
            setContent {
                Themed(settings, density, clock, ticking) {
                    Box(Modifier.fillMaxSize()) {
                        OverSpeedHost()
                        EqSheetHost()
                        AaSwitchingOverlay()
                    }
                }
            }
        }
        root.addView(warning, FrameLayout.LayoutParams(match, match))
        host.attach(root)
        return host
    }

    const val TAG_HUB_VIEW = "aa_hub_chrome"
    const val TAG_WARNING_VIEW = "aa_overspeed"

    /**
     * The bar's inset from its corner plus room for its shadow. Top-left by default (Android Auto keeps its
     * own turn card top-right); the phone can move it top-right (`hub_aa_bar_side`).
     */
    internal fun barPadding(side: AaBarSide): Modifier = if (side == AaBarSide.RIGHT) {
        Modifier.absolutePadding(
            left = 24.dp, top = AaLayouts.BAR_INSET_DP.dp, right = (AaLayouts.BAR_INSET_DP + AaLayouts.SAFE_RIGHT_DP).dp, bottom = 30.dp,
        )
    } else {
        Modifier.absolutePadding(left = AaLayouts.BAR_INSET_DP.dp, top = AaLayouts.BAR_INSET_DP.dp, right = 24.dp, bottom = 30.dp)
    }


    @Composable
    private fun Themed(
        settings: HubSettings.Values, density: Density, clock: Clock, ticking: Boolean, content: @Composable () -> Unit,
    ) {
        CompositionLocalProvider(
            LocalDensity provides density, LocalHubSettings provides settings,
            LocalHubClock provides clock, LocalHubTicks provides ticking,
        ) { HubTheme(settings.theme) { content() } }
    }

    /** Hub settings from the app's preferences, as CarSession reads them. */
    fun settings(context: Context): HubSettings.Values =
        HubSettings.read(androidx.preference.PreferenceManager.getDefaultSharedPreferences(context))
}

/**
 * The lifecycle, saved-state and view-model owners Compose needs inside a Presentation (a plain Dialog).
 * Same approach as HubPresentation; the owner drives it from its onStart/onStop.
 */
class ComposeHost : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun attach(view: View) {
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
    }

    fun start() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun stop() {
        if (registry.currentState.isAtLeast(Lifecycle.State.RESUMED)) registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        if (registry.currentState.isAtLeast(Lifecycle.State.STARTED)) registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    /** Cleanup that belongs to what this host shows (e.g. a preferences listener); run once in [destroy]. */
    var onDestroy: (() -> Unit)? = null

    fun destroy() {
        onDestroy?.invoke()
        onDestroy = null
        stop()
        if (registry.currentState.isAtLeast(Lifecycle.State.CREATED)) registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

/**
 * Compose-only stand-in for the car screen around Android Auto: [aa] (a fake map in tests and previews) placed
 * where AaChrome puts the real video, with the same bar or sidebar. Screenshot goldens render this.
 */
@Composable
fun AaChromePreview(
    layout: AaLayout,
    carWidthPx: Int,
    onHome: () -> Unit = {},
    barSide: AaBarSide = AaBarSide.LEFT,
    onSwitchLayout: (() -> Unit)? = null,
    barCollapsed: Boolean = false,
    onFlip: (() -> Unit)? = null,
    onCollapse: ((Boolean) -> Unit)? = null,
    aa: @Composable () -> Unit = { FakeAaSurface() },
) {
    Box(Modifier.fillMaxSize()) {
        when (layout) {
            AaLayout.SPLIT -> {
                val fraction = AaLayouts.splitAaWidth(carWidthPx).toFloat() / carWidthPx
                val direction = LocalLayoutDirection.current
                // Android Auto stays on the left in Arabic too; only the sidebar's own content is right-to-left.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(fraction).fillMaxSize()) { aa() }
                        Box(Modifier.weight(1f - fraction).fillMaxSize()) {
                            CompositionLocalProvider(LocalLayoutDirection provides direction) { HubSidebar(onHome, onSwitchLayout = onSwitchLayout) }
                        }
                    }
                }
            }
            AaLayout.FULL_BAR -> {
                aa()
                val corner = if (barSide == AaBarSide.RIGHT) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft
                Box(Modifier.align(corner)) {
                    HubBarChrome(onHome, barSide, barCollapsed, onSwitchLayout, onFlip = onFlip, onCollapse = onCollapse)
                }
            }
            AaLayout.PLAIN -> aa()
        }
        if (layout != AaLayout.PLAIN) {
            OverSpeedHost()
            EqSheetHost()
            AaSwitchingOverlay()
        }
    }
}

/** WS4's over-speed warning fed like HubRoot feeds it. The car shows one Presentation at a time, so one tone. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.OverSpeedHost() {
    val drive by HubServices.drive.state.collectAsState()
    val s = LocalHubSettings.current
    OverSpeedWarning(drive.speedKmh, s.speedLimitKmh, drive.hasFix, s.speedAlertSound)
}
