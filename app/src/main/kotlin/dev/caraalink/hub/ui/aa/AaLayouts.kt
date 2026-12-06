package dev.caraalink.hub.ui.aa

import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import kotlin.math.roundToInt

/**
 * How Android Auto shares the car screen with the Hub (`aa_layout`), as pure geometry so it is unit tested.
 * - FULL_BAR: AA fills the screen, the Hub's bar floats over its top edge.
 * - SPLIT: AA is asked (through width_margin) to lay out for the left [SPLIT_AA_FRACTION] of the screen;
 *   the Hub's sidebar fills the rest.
 * - PLAIN: AA alone, as in v1.3.0. Always the answer when the Hub is off.
 */
object AaLayouts {
    /** 880 of 1280 px for Android Auto, as in the prototype. */
    const val SPLIT_AA_FRACTION = 880f / 1280f

    fun active(s: HubSettings.Values): AaLayout = if (s.hubEnabled) s.aaLayout else AaLayout.PLAIN

    /** Width in car pixels that Android Auto gets in split layout. */
    fun splitAaWidth(carWidth: Int): Int = (carWidth * SPLIT_AA_FRACTION).roundToInt().coerceIn(1, carWidth.coerceAtLeast(1))

    /**
     * The car-screen rectangle Android Auto draws in, as (width, height) of a [carWidth]x[carHeight] screen;
     * it is pinned to the left edge. The rest of the width is the sidebar's.
     */
    fun aaArea(layout: AaLayout, carWidth: Int, carHeight: Int): Pair<Int, Int> =
        if (layout == AaLayout.SPLIT) splitAaWidth(carWidth) to carHeight else carWidth to carHeight

    /**
     * Width and height margins to ask Android Auto for so its content has the shape of [aaArea]: the same
     * "crop to the target aspect" rule as AaServiceDiscovery.autoMargin, aimed at the AA part of the screen.
     * Zero when the car size is unknown.
     */
    fun splitMargins(videoWidth: Int, videoHeight: Int, carWidth: Int, carHeight: Int): Pair<Int, Int> {
        if (carWidth <= 0 || carHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return 0 to 0
        val (aw, ah) = aaArea(AaLayout.SPLIT, carWidth, carHeight)
        val target = aw.toFloat() / ah
        val video = videoWidth.toFloat() / videoHeight
        return when {
            video > target + 0.01f -> (videoWidth - (videoHeight * target).toInt()).coerceAtLeast(0) to 0
            video < target - 0.01f -> 0 to (videoHeight - (videoWidth / target).toInt()).coerceAtLeast(0)
            else -> 0 to 0
        }
    }

    enum class Change { NONE, REDRAW, RECONNECT }

    /**
     * What a running Android Auto session opened in [opened] needs when the layout becomes [now]:
     * split changes the margins AA was given, which only a reconnect can apply; bar on/off is just a redraw.
     */
    fun change(opened: AaLayout?, now: AaLayout): Change = when {
        opened == null || opened == now -> Change.NONE
        opened == AaLayout.SPLIT || now == AaLayout.SPLIT -> Change.RECONNECT
        else -> Change.REDRAW
    }

    /** Height of the floating bar, in Hub dp (1 dp = 1 prototype px on a 1280x720 screen). */
    const val BAR_HEIGHT_DP = 80
    const val BAR_INSET_DP = 20

    /**
     * Extra room on the right edge: Amr's car panel overscans and hides about 2% of the image's right side
     * (≈40 px of 1920, photo 2026-12-06). In Hub dp, where the screen is 1280 wide, that is 28.
     */
    const val SAFE_RIGHT_DP = 28

    /** The other one of bar and split, for the switch button on the car (PLAN §8 row 25). */
    fun other(layout: AaLayout): AaLayout = if (layout == AaLayout.SPLIT) AaLayout.FULL_BAR else AaLayout.SPLIT

    /** Saves [layout]; CarSession's watcher reconnects Android Auto with the new margins. */
    fun save(prefs: android.content.SharedPreferences, layout: AaLayout) {
        prefs.edit().putString(HubSettings.AA_LAYOUT, layout.key).apply()
    }
}

/** Which top corner the floating bar sits in (`hub_aa_bar_side`), on the screen as seen, in both languages. */
enum class AaBarSide(val key: String) {
    LEFT("left"), RIGHT("right");

    fun other(): AaBarSide = if (this == LEFT) RIGHT else LEFT

    companion object {
        const val PREF = "hub_aa_bar_side"
        /** The bar folded down to one round chip in its corner (car-side handle). */
        const val PREF_COLLAPSED = "hub_aa_bar_collapsed"
        fun of(key: String?): AaBarSide = entries.firstOrNull { it.key == key } ?: LEFT
        fun read(prefs: android.content.SharedPreferences): AaBarSide = of(prefs.getString(PREF, null))
    }
}

/**
 * A bar <-> split switch restarts Android Auto (its margins are fixed for a session), which takes a few seconds.
 * This keeps the car's switch button from stacking restarts and tells the car screen to show "switching"
 * until the new session's first frame (PLAN §8 row 26).
 */
object AaSwitch {
    /** Taps closer together than this are ignored. */
    const val DEBOUNCE_MS = 4_000L

    /** The overlay never stays longer than this, even if no frame ever arrives. */
    const val OVERLAY_MAX_MS = 15_000L

    private val since = kotlinx.coroutines.flow.MutableStateFlow(0L)

    /** When the switch in progress started (wall clock ms), or 0 when none is. */
    val busySince: kotlinx.coroutines.flow.StateFlow<Long> = since

    @Volatile private var lastAt = 0L

    fun busy(now: Long): Boolean = since.value != 0L && now - since.value < OVERLAY_MAX_MS

    /** A tap on the car's switch button: true if it may switch now, false while one is still going. */
    @Synchronized
    fun tryBegin(now: Long): Boolean {
        if (busy(now) || (lastAt != 0L && now - lastAt < DEBOUNCE_MS)) return false
        lastAt = now
        since.value = now
        return true
    }

    /** A switch that did not come from the car button (the phone's settings): show the overlay too. */
    @Synchronized
    fun markBusy(now: Long) {
        if (busy(now)) return
        lastAt = now
        since.value = now
    }

    /** The new session shows video, or gave up: hide the overlay. */
    fun done() {
        since.value = 0L
    }

    internal fun reset() {
        lastAt = 0L
        since.value = 0L
    }
}
