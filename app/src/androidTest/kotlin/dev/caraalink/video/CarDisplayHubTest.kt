package dev.caraalink.video

import android.content.Context
import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.fakes.HubFakes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/** Device tests D-3 and D-4: the car's virtual display, rendered into an ImageReader instead of the encoder. */
@RunWith(AndroidJUnit4::class)
class CarDisplayHubTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val frames = AtomicInteger()
    private val thread = HandlerThread("car-frames").apply { start() }
    private lateinit var reader: ImageReader
    private var display: CarDisplay? = null

    @Before
    fun setUp() {
        HubServices.installFakes(HubFakes())
        reader = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3)
        reader.setOnImageAvailableListener({ r ->
            r.acquireLatestImage()?.close()
            frames.incrementAndGet()
        }, Handler(thread.looper))
    }

    @After
    fun tearDown() {
        display?.release()
        Thread.sleep(500)
        reader.close()
        thread.quitSafely()
    }

    // D-3: the Hub at rest still gives the encoder at least one frame a second, for a full minute.
    @Test
    fun hubKeepsFramesComingAtRest() {
        val d = CarDisplay(context, onOpenAa = {}, hubNavigator = HubBackStack(), hubSettings = { HubSettings.Values() })
        display = d
        d.attach(reader.surface, W, H)
        d.showHub(HubScreen.HOME)
        Thread.sleep(5_000) // first composition and font load
        assertEquals(CarDisplay.Mode.HUB, d.mode)
        val start = frames.get()
        Thread.sleep(60_000)
        val got = frames.get() - start
        assertTrue("only $got frames in 60 s", got >= 60)
    }

    // D-4: with no Hub (as with hub_enabled=false) the original status screens still render.
    @Test
    fun statusScreensRenderWithoutHub() {
        val d = CarDisplay(context, onOpenAa = {})
        display = d
        d.attach(reader.surface, W, H)
        for (screen in listOf(CarScreen.STARTING, CarScreen.WAITING, CarScreen.NOT_RESPONDING, CarScreen.CLOSED)) {
            val before = frames.get()
            d.showStatus(screen)
            d.redraw()
            Thread.sleep(1_500)
            assertEquals(CarDisplay.Mode.STATUS, d.mode)
            assertEquals(screen, d.screen)
            assertTrue("$screen drew no frame", frames.get() > before)
        }
        // A Hub request without a Hub does nothing.
        d.showHub(HubScreen.HOME)
        Thread.sleep(500)
        assertEquals(CarDisplay.Mode.STATUS, d.mode)
    }

    private companion object { const val W = 1280; const val H = 720 }
}
