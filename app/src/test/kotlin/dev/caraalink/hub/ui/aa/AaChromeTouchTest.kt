package dev.caraalink.hub.ui.aa

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.HubSettings.AaLayout
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.eq.EqSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.roundToInt

/**
 * The Hub around Android Auto must not steal AA's touches: outside the bar (or the sidebar) every touch reaches
 * the AA view; on the bar it does not. Real view hierarchy, as AaCarPresentation builds it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class AaChromeTouchTest {

    private companion object {
        /** AaLayouts.SAFE_RIGHT_DP at this test's density (1 dp = 1 px on the 1280-wide car). */
        const val SAFE = AaLayouts.SAFE_RIGHT_DP
    }

    private val fakes = HubFakes.fixed()
    private var aaTouches = 0
    private lateinit var root: FrameLayout
    private lateinit var aa: View

    @Before fun installFakes() {
        HubServices.installFakes(fakes)
        AaSwitch.reset()
    }

    @After fun closeSheet() = EqSheet.close()

    private fun build(layout: AaLayout, settings: HubSettings.Values = HubSettings.Values(aaLayout = layout)): ComposeHost? {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        root = FrameLayout(activity)
        aa = View(activity).apply {
            setOnTouchListener { _, ev -> if (ev.actionMasked == MotionEvent.ACTION_DOWN) aaTouches++; true }
        }
        val host = AaChrome.install(root, aa, layout, settings, 1280, 720, onHome = {}, clock = fakes.clock, ticking = false)
        activity.setContentView(root)
        host?.start()
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1280, 720)
        shadowOf(Looper.getMainLooper()).idle()
        return host
    }

    private fun tap(x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val ev = MotionEvent.obtain(t, t, action, x, y, 0)
            root.dispatchTouchEvent(ev)
            ev.recycle()
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun hubView(): View = root.findViewWithTag(AaChrome.TAG_HUB_VIEW)

    /** Where the bar's view really ends on screen (it is moved with its translation). */
    private fun barRight(): Int = (hubView().x + hubView().width).roundToInt()

    private fun prefs() = androidx.preference.PreferenceManager.getDefaultSharedPreferences(
        androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>(),
    )

    /** A finger pressing at [x], [y], moving by [dx], [dy] in small steps, and lifting. */
    private fun drag(x: Float, y: Float, dx: Float, dy: Float, steps: Int = 20): List<Int> {
        val down = SystemClock.uptimeMillis()
        val trail = mutableListOf<Int>()
        fun send(action: Int, at: Long, px: Float, py: Float) {
            val ev = MotionEvent.obtain(down, at, action, px, py, 0)
            root.dispatchTouchEvent(ev)
            ev.recycle()
            shadowOf(Looper.getMainLooper()).idle()
            trail += hubView().x.roundToInt()
        }
        send(MotionEvent.ACTION_DOWN, down, x, y)
        for (i in 1..steps) send(MotionEvent.ACTION_MOVE, down + i * 16L, x + dx * i / steps, y + dy * i / steps)
        send(MotionEvent.ACTION_UP, down + (steps + 1) * 16L, x + dx, y + dy)
        return trail
    }

    @Test
    fun barTakesOnlyItsOwnTouches() {
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        assertTrue("bar is a strip, not a full-screen layer: ${bar.width}x${bar.height}", bar.width < 1280 && bar.height < 150)
        assertEquals("bar sits in the top-left corner", 0, bar.left)
        tap(640f, 500f) // middle of the map
        tap(1240f, 40f) // top-right corner, away from the bar
        tap(bar.left + 10f, bar.top + 10f) // the bar's shadow margin, outside the pill
        assertEquals(3, aaTouches)
        tap(bar.left + bar.width / 2f, bar.top + 20f + 40f) // on the pill
        assertEquals("a tap on the bar must not reach Android Auto", 3, aaTouches)
        assertEquals(1280, aa.width)
        assertEquals("the over-speed layer covers the screen but lets touches through", 1280,
            root.findViewWithTag<View>(AaChrome.TAG_WARNING_VIEW).width)
    }

    @Test
    fun barMovesToTheTopRightWhenPicked() {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>(),
        ).edit().putString(AaBarSide.PREF, AaBarSide.RIGHT.key).commit()
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        assertEquals("bar sits in the top-right corner, short of the overscan", 1280 - SAFE, barRight())
        tap(40f, 40f) // top-left corner, now free for Android Auto
        assertEquals(1, aaTouches)
        tap(bar.x + bar.width / 2f, bar.y + 20f + 40f) // on the pill
        assertEquals(1, aaTouches)
    }

    /** Lets the car views' compositions see a state change made outside them, then lays them out again. */
    private fun settleCompose() {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        relayout()
    }

    private fun relayout() {
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1280, 720)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun barFlipsAndFoldsLiveWithoutRebuilding() {
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<Application>(),
        )
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        assertEquals(0, bar.left)
        val fullWidth = bar.width
        prefs.edit().putString(AaBarSide.PREF, AaBarSide.RIGHT.key).commit()
        relayout()
        assertEquals("same view, now in the top-right corner", 1280 - SAFE, barRight())
        prefs.edit().putBoolean(AaBarSide.PREF_COLLAPSED, true).commit()
        relayout()
        assertTrue("folded to a chip: ${hubView().width} < $fullWidth", hubView().width < 200)
        tap(400f, 40f) // where the bar used to be: Android Auto again
        assertEquals(1, aaTouches)
    }

    @Test
    fun barIsDraggedByItsGripAndRemembersThePlace() {
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        // The grip leads the row: on the right end of the pill in Arabic (pill = view less 24 px shadow room).
        val gripX = bar.x + bar.width - 24f - 4f - 17f
        val gripY = bar.y + 20f + 40f
        drag(gripX, gripY, dx = -300f, dy = 200f)
        relayout()
        val room = AaBarPosition.Room.of(1280, 720, bar.width, bar.height, SAFE)
        assertTrue("left edge can't go past 0: ${bar.x}", bar.x >= 0f)
        assertEquals("moved down with the finger", 200f, bar.y, 2f)
        val saved = AaBarPosition.decode(prefs().getString(AaBarPosition.PREF, null))
        assertEquals("the place is saved when the finger lifts", bar.y / room.height, saved!!.y, 0.02f)
        tap(640f, 40f) // where the bar was: Android Auto again
        assertEquals(1, aaTouches)
    }

    @Test
    fun aDragFromThePillMovesTheBarExactlyWithTheFinger() {
        prefs().edit().putString(AaBarPosition.PREF, "1,0").commit()
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        val startX = bar.x
        val startWidth = bar.width
        val trail = drag(bar.x + bar.width - 24f - 4f - 17f, bar.y + 60f, dx = -400f, dy = 0f)
        relayout()
        // The bar follows the finger exactly, instead of drifting as its own view moves under it (or re-sizes:
        // now on the left half, its left edge must stay where the finger left it).
        assertEquals("width $startWidth -> ${bar.width}, x from $startX: $trail", startX - 400f, bar.x, 2f)
    }

    @Test
    fun aTapOnTheGripNeitherMovesTheBarNorReachesAndroidAuto() {
        build(AaLayout.FULL_BAR)
        val bar = hubView()
        val (x, y) = bar.x to bar.y
        tap(bar.x + bar.width - 24f - 4f - 17f, bar.y + 60f)
        relayout()
        assertEquals(x, bar.x, 0f)
        assertEquals(y, bar.y, 0f)
        assertEquals(0, aaTouches)
        assertNull("a tap saves no place", prefs().getString(AaBarPosition.PREF, null))
    }

    @Test
    fun splitSidesSwapLiveAndAndroidAutoKeepsItsWidth() {
        build(AaLayout.SPLIT)
        prefs().edit().putString(AaSplitSide.PREF, AaSplitSide.AA_RIGHT.key).commit()
        relayout()
        assertEquals(880, aa.width)
        assertEquals("AA on the right, short of the overscan", 1280 - 880 - SAFE, aa.left)
        assertEquals(0, hubView().left)
        assertEquals(1280 - 880 - SAFE, hubView().width)
        tap(1000f, 360f)
        assertEquals(1, aaTouches)
        tap(200f, 360f) // the sidebar, now on the left
        assertEquals(1, aaTouches)
    }

    @Test
    fun openEqualizerKeepsTapsOffAndroidAuto() {
        build(AaLayout.SPLIT)
        tap(400f, 360f)
        assertEquals(1, aaTouches)
        EqSheet.open()
        settleCompose()
        tap(400f, 360f) // on the sheet, over the map
        assertEquals("the open sheet takes the tap", 1, aaTouches)
        EqSheet.close()
        settleCompose()
        tap(400f, 360f)
        assertEquals(2, aaTouches)
    }

    @Test
    fun splitLeavesTheLeftPartToAndroidAuto() {
        build(AaLayout.SPLIT)
        assertEquals(880, aa.width)
        assertEquals(0, aa.left)
        assertEquals(880, hubView().left)
        tap(400f, 360f)
        assertEquals(1, aaTouches)
        tap(1100f, 360f) // sidebar
        assertEquals(1, aaTouches)
    }

    /** Plain layout and Hub off: nothing but AA, filling the screen as in v1.3.0. */
    @Test
    fun plainAndHubOffAddNothing() {
        assertNull(build(AaLayout.PLAIN))
        assertEquals(1, root.childCount)
        assertEquals(1280, aa.width)
        val off = HubSettings.Values(hubEnabled = false, aaLayout = AaLayout.SPLIT)
        assertNull(build(AaLayouts.active(off), off))
        assertEquals(1, root.childCount)
    }
}
