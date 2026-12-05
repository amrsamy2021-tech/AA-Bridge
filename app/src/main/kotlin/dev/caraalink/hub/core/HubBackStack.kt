package dev.caraalink.hub.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Hub's router: which [HubScreen] is on top, and the way back.
 * Home is always the bottom of the stack, so the car's BACK key never leaves the Hub by itself.
 */
class HubBackStack(
    start: HubScreen = HubScreen.HOME,
    private val onOpenAndroidAuto: () -> Unit = {},
) : HubNavigator {

    private val stack = ArrayDeque<HubScreen>().apply {
        if (start != HubScreen.HOME) add(HubScreen.HOME)
        add(start)
    }
    private val _current = MutableStateFlow(start)
    val current: StateFlow<HubScreen> = _current.asStateFlow()

    /** Snapshot of the stack, bottom first; for tests and logs. */
    val screens: List<HubScreen> @Synchronized get() = stack.toList()

    @Synchronized
    override fun go(s: HubScreen) {
        when {
            s == stack.last() -> return
            // Going Home (car HOME key, the Home button) clears the way back.
            s == HubScreen.HOME -> { stack.clear(); stack.add(HubScreen.HOME) }
            // Welcome and Waiting replace whatever was on top instead of piling up.
            stack.last() == HubScreen.WELCOME || stack.last() == HubScreen.WAITING -> { stack.removeLast(); push(s) }
            else -> push(s)
        }
        _current.value = stack.last()
    }

    private fun push(s: HubScreen) {
        stack.remove(s) // a screen already in the stack moves to the top instead of appearing twice
        if (stack.isEmpty() && s != HubScreen.HOME) stack.add(HubScreen.HOME)
        stack.add(s)
    }

    /** Pops one screen. False when already on Home: the caller leaves things as they are. */
    @Synchronized
    override fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeLast()
        _current.value = stack.last()
        return true
    }

    override fun openAndroidAuto() = onOpenAndroidAuto()
}
