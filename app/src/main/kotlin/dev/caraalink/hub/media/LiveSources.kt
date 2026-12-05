package dev.caraalink.hub.media

import dev.caraalink.hub.core.MediaCmd
import dev.caraalink.hub.core.MediaSource
import dev.caraalink.hub.core.NavSource
import dev.caraalink.hub.core.NavStep
import dev.caraalink.hub.core.NowPlaying
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Now playing on the phone, filled by [HubNotificationListener] once the user allows notification access.
 * Null until then, and whenever nothing plays.
 */
object LiveMediaSource : MediaSource {
    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val nowPlaying: StateFlow<NowPlaying?> = _now.asStateFlow()

    /** Set by the listener to the controls of the session on screen; null when there is none. */
    @Volatile internal var controls: ((MediaCmd) -> Unit)? = null

    internal fun publish(value: NowPlaying?) { _now.value = value }

    override fun send(cmd: MediaCmd) { controls?.invoke(cmd) }
}

/** Google Maps' next turn, filled by [HubNotificationListener]; null when Maps is not navigating. */
object LiveNavSource : NavSource {
    private val _step = MutableStateFlow<NavStep?>(null)
    override val step: StateFlow<NavStep?> = _step.asStateFlow()

    internal fun publish(value: NavStep?) { _step.value = value }
}
