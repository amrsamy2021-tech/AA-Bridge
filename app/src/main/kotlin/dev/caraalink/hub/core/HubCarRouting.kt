package dev.caraalink.hub.core

/**
 * Pure decisions behind the car-session hooks, kept apart from CarSession so they can be unit tested.
 * With the Hub off every answer is exactly what v1.3.0 did.
 */
object HubCarRouting {

    /** What is on the car screen right now. */
    enum class Surface { STATUS, HUB, AA }

    enum class KeyAction {
        /** v1.3.0: leave Android Auto and show the Closed screen. */
        CLOSE_AA,
        /** Show the Hub's Home screen; a running Android Auto session stays alive behind it. */
        HUB_HOME,
        /** Show the Hub where it was left; Android Auto stays alive. */
        SHOW_HUB,
        /** Pop the Hub's own back stack (stays on Home when already there). */
        HUB_BACK,
    }

    fun onCarKey(hubEnabled: Boolean, surface: Surface, isHome: Boolean, isBack: Boolean): KeyAction? {
        if (!isHome && !isBack) return null
        if (!hubEnabled) return KeyAction.CLOSE_AA
        return when {
            isHome -> KeyAction.HUB_HOME
            surface == Surface.HUB -> KeyAction.HUB_BACK
            else -> KeyAction.SHOW_HUB
        }
    }

    enum class FirstScreen { OPEN_AA, SUPPORT_PAGE, HUB_WELCOME }

    /** The first thing the car shows once its display exists. */
    fun firstScreen(hubEnabled: Boolean, startOnConnect: Boolean, showSupportPage: Boolean): FirstScreen = when {
        showSupportPage -> FirstScreen.SUPPORT_PAGE
        hubEnabled && startOnConnect -> FirstScreen.HUB_WELCOME
        else -> FirstScreen.OPEN_AA
    }

    /** Where the car goes when Android Auto is left or ends by itself: the Closed screen, or the Hub. */
    fun afterAaClosed(hubEnabled: Boolean): Surface = if (hubEnabled) Surface.HUB else Surface.STATUS

    /**
     * Whether losing Android Auto's video surface should end the session. Only when the car went to a
     * status screen: the Hub keeps the session alive so the AA tile comes straight back (U-CS-2).
     * v1.3.0 only had STATUS and AA, so this is the same rule it used.
     */
    fun stopAaOnSurfaceLoss(surface: Surface): Boolean = surface == Surface.STATUS
}
