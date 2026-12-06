package dev.caraalink.hub.ui.ws4

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.caraalink.hub.core.HubBackStack
import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.HubServices
import dev.caraalink.hub.core.HubSettings
import dev.caraalink.hub.core.MaintItem
import dev.caraalink.hub.core.MaintRepo
import dev.caraalink.hub.core.fakes.HubFakes
import dev.caraalink.hub.ui.HubRoot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A fresh install (empty maintenance table) gets the four standard items, not an empty screen. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "ar-w1280dp-h720dp-land-mdpi")
class MaintEmptyTest {

    @get:Rule val compose = createComposeRule()

    private val fakes = HubFakes.fixed()
    private val repo = object : MaintRepo {
        val list = MutableStateFlow(emptyList<MaintItem>())
        override val items: Flow<List<MaintItem>> = list
        override suspend fun upsert(i: MaintItem) = list.update { old -> old.filter { it.id != i.id } + i }
        override suspend fun markDone(id: Long, km: Float?) = Unit
    }

    @Before fun install() {
        HubServices.installFakes(fakes)
        HubServices.maint = repo
    }

    @Test
    fun emptyTableIsSeededWithFourItems() {
        val nav = HubBackStack(start = HubScreen.MAINT)
        compose.setContent { HubRoot(nav, settings = HubSettings.Values(), clock = fakes.clock, ticking = false) }
        compose.waitForIdle()
        assertEquals(listOf(1L, 2L, 3L, 4L), repo.list.value.map { it.id })
        assertEquals("تغيير الزيت", repo.list.value.first().name)
        compose.onNodeWithTag("clay_oil", useUnmergedTree = true).assertExists()
    }
}
