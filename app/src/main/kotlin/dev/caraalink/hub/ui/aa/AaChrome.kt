package dev.caraalink.hub.ui.aa

import android.content.Context
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.preference.PreferenceManager
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.caraalink.hub.ui.rememberDayLook
import dev.caraalink.hub.core.HubGraph
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.ui.LocalHubClock
import dev.caraalink.hub.ui.LocalHubSettings
import dev.caraalink.hub.ui.LocalHubTicks
import dev.caraalink.hub.ui.eq.EqSheetHost
import dev.caraalink.hub.ui.speedo.OverSpeedWarning
import dev.caraalink.hub.ui.road.RoadAlertHost
import dev.caraalink.hub.ui.road.rememberSpeedLimitKmh
import dev.caraalink.hub.ui.theme.HubTheme
import dev.caraalink.hub.ui.theme.hubCanvasScale
import java.time.Clock
import kotlin.math.roundToInt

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
        val prefs = PreferenceManager.getDefaultSharedPreferences(root.context)
        // A switch restarts Android Auto: ignore taps while one is going (PLAN §8 row 26).
        val onSwitch = { if (AaSwitch.tryBegin(System.currentTimeMillis())) AaLayouts.save(prefs, AaLayouts.other(layout)) }
        val safeRightPx = (AaLayouts.SAFE_RIGHT_DP * density.density).roundToInt()
        val chrome = HubChromeParts(root, aaArea, hub, prefs, onHome, onSwitch) { content ->
            hub.setContent { Themed(settings, density, clock, ticking, content) }
        }
        val listener = if (layout == AaLayout.SPLIT) installSplit(chrome, carWidth, safeRightPx) else installBar(chrome, safeRightPx)
        prefs.registerOnSharedPreferenceChangeListener(listener) // the host keeps the listener alive
        host.onDestroy = { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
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

    /** What both layouts put on the car screen: the root, AA's view, the Hub's view and their wiring. */
    private class HubChromeParts(
        val root: FrameLayout,
        val aaArea: View,
        val hub: ComposeView,
        val prefs: SharedPreferences,
        val onHome: () -> Unit,
        val onSwitch: () -> Unit,
        val setContent: (@Composable () -> Unit) -> Unit,
    )

    /**
     * Split: Android Auto on one side, the sidebar on the other. The ⇄ in the sidebar (and the phone) swaps the
     * sides at once: AA keeps its width, so its session and margins stay as they are (PLAN §8 row 29).
     */
    private fun installSplit(parts: HubChromeParts, carWidth: Int, safeRightPx: Int): OnSharedPreferenceChangeListener {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val aaSide = mutableStateOf(AaSplitSide.read(parts.prefs))
        fun frames() = AaLayouts.splitFrames(carWidth, aaSide.value, safeRightPx)
        val f = frames()
        parts.root.addView(parts.aaArea, FrameLayout.LayoutParams(f.aaWidth, match, Gravity.LEFT or Gravity.TOP).apply { leftMargin = f.aaLeft })
        parts.setContent {
            HubSidebar(
                parts.onHome, onSwitchLayout = parts.onSwitch, aaSide = aaSide.value,
                onSwapSides = { parts.prefs.edit().putString(AaSplitSide.PREF, aaSide.value.other().key).apply() },
            )
        }
        parts.root.addView(parts.hub, FrameLayout.LayoutParams(f.hubWidth, match, Gravity.LEFT or Gravity.TOP).apply { leftMargin = f.hubLeft })
        return OnSharedPreferenceChangeListener { p, key ->
            if (key != AaSplitSide.PREF) return@OnSharedPreferenceChangeListener
            parts.hub.post {
                aaSide.value = AaSplitSide.read(p)
                val n = frames()
                parts.aaArea.updateFrame(n.aaLeft, n.aaWidth)
                parts.hub.updateFrame(n.hubLeft, n.hubWidth)
            }
        }
    }

    /**
     * Full: Android Auto fills the screen and the bar floats over it. The bar's view is only as big as the bar
     * (plus room for its shadow), so a touch anywhere else goes straight to AA; it is dragged by its grip,
     * flipped by ⇄ and folded by ‹/›, all without restarting Android Auto (PLAN §8 rows 25, 26, 29).
     */
    private fun installBar(parts: HubChromeParts, safeRightPx: Int): OnSharedPreferenceChangeListener {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        parts.root.addView(parts.aaArea, FrameLayout.LayoutParams(match, match))
        val side = mutableStateOf(AaBarSide.LEFT)
        val collapsed = mutableStateOf(parts.prefs.getBoolean(AaBarSide.PREF_COLLAPSED, false))
        // The bar's view rides in a frame that notes the finger; the frame is what moves and carries the tag.
        val frame = FingerFrame(parts.root.context).apply { tag = TAG_HUB_VIEW }
        parts.hub.tag = null
        frame.addView(parts.hub, FrameLayout.LayoutParams(wrap, wrap))
        val mover = AaBarMover(frame, parts.root, safeRightPx, parts.prefs) { side.value = it }
        parts.setContent {
            HubBarChrome(
                onHome = parts.onHome, side = side.value, collapsed = collapsed.value, onSwitchLayout = parts.onSwitch,
                onFlip = { AaBarPosition.save(parts.prefs, mover.position.flipped()) },
                onCollapse = { c -> parts.prefs.edit().putBoolean(AaBarSide.PREF_COLLAPSED, c).apply() },
                drag = mover.drag,
            )
        }
        parts.root.addView(frame, FrameLayout.LayoutParams(wrap, wrap, Gravity.LEFT or Gravity.TOP))
        return OnSharedPreferenceChangeListener { p, key ->
            frame.post {
                when (key) {
                    AaBarPosition.PREF -> mover.place(AaBarPosition.read(p))
                    // The phone's left/right setting: that side's edge, same height.
                    AaBarSide.PREF -> AaBarPosition.save(p, mover.position.onSide(AaBarSide.read(p)))
                    AaBarSide.PREF_COLLAPSED -> collapsed.value = p.getBoolean(AaBarSide.PREF_COLLAPSED, false)
                }
            }
        }
    }

    private fun View.updateFrame(left: Int, width: Int) {
        val lp = layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = left
        lp.width = width
        layoutParams = lp
    }

    const val TAG_HUB_VIEW = "aa_hub_chrome"
    const val TAG_WARNING_VIEW = "aa_overspeed"

    /** The bar's inset from the screen edges plus room for its shadow (the overscanned right strip is kept free separately). */
    internal fun barPadding(): Modifier = Modifier.absolutePadding(
        left = AaLayouts.BAR_INSET_DP.dp, top = AaLayouts.BAR_INSET_DP.dp, right = 24.dp, bottom = 30.dp,
    )

    @Composable
    private fun Themed(
        settings: HubSettings.Values, density: Density, clock: Clock, ticking: Boolean, content: @Composable () -> Unit,
    ) {
        CompositionLocalProvider(
            LocalDensity provides density, LocalHubSettings provides settings,
            LocalHubClock provides clock, LocalHubTicks provides ticking,
        ) { HubTheme(colors = rememberDayLook(settings, clock, ticking).colors) { content() } }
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
    splitSide: AaSplitSide = AaSplitSide.AA_LEFT,
    onSwapSides: (() -> Unit)? = null,
    drag: BarDrag? = null,
    aa: @Composable () -> Unit = { FakeAaSurface() },
) {
    Box(Modifier.fillMaxSize()) {
        when (layout) {
            AaLayout.SPLIT -> {
                val direction = LocalLayoutDirection.current
                // The car screen is laid out left to right in Arabic too; only the sidebar's own content is right-to-left.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        // Same frames as the car, scaled from car px to this canvas.
                        val px = maxWidth / carWidthPx
                        val f = AaLayouts.splitFrames(carWidthPx, splitSide, (AaLayouts.SAFE_RIGHT_DP * carWidthPx / maxWidth.value).toInt())
                        Box(Modifier.offset(x = px * f.aaLeft).width(px * f.aaWidth).fillMaxHeight()) { aa() }
                        Box(Modifier.offset(x = px * f.hubLeft).width(px * f.hubWidth).fillMaxHeight()) {
                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                HubSidebar(onHome, onSwitchLayout = onSwitchLayout, aaSide = splitSide, onSwapSides = onSwapSides)
                            }
                        }
                    }
                }
            }
            AaLayout.FULL_BAR -> {
                aa()
                val corner = if (barSide == AaBarSide.RIGHT) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft
                val safe = if (barSide == AaBarSide.RIGHT) AaLayouts.SAFE_RIGHT_DP.dp else 0.dp
                Box(Modifier.align(corner).absolutePadding(right = safe)) {
                    HubBarChrome(
                        onHome, barSide, barCollapsed, onSwitchLayout, onFlip = onFlip, onCollapse = onCollapse,
                        drag = drag,
                    )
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
    // Road alerts (WS7) first, so the over-speed warning stays on top; the road's own limit when known.
    RoadAlertHost(overAndroidAuto = true)
    OverSpeedWarning(drive.speedKmh, rememberSpeedLimitKmh(), drive.hasFix, s.speedAlertSound)
}
