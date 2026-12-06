package dev.caraalink.hub.voice

import dev.caraalink.hub.core.HubScreen

/** What a command produced: words to show and say, and where the car screen goes next. */
sealed interface VoiceOutcome {
    /** Show and speak [text], then [then]. */
    data class Say(val text: String, val then: After = After.Close) : VoiceOutcome

    /** A risky action waits for yes or no; [onYes] does it and says how it went. */
    class Ask(val question: String, val onYes: suspend () -> Say) : VoiceOutcome {
        override fun toString() = "Ask($question)"
    }

    /** Nothing to say (a cancel). */
    data object Quiet : VoiceOutcome

    sealed interface After {
        /** Back to the screen the driver was on. */
        data object Close : After
        data class Open(val screen: HubScreen) : After
        data object AndroidAuto : After
    }
}

/** The Android-only side effects the router needs; [dev.caraalink.hub.voice.android.AndroidVoiceActions] in the app. */
interface VoiceActions {
    /** The saved home / work address or "lat,lon", or null when the driver has not set it. */
    fun place(kind: Place): String?
    /** Opens Google Maps: turn-by-turn to [query], or a nearby search when [nearby]. False when Maps did not open. */
    fun navigate(query: String, nearby: Boolean): Boolean
    /** Price per litre of the grade last filled. */
    fun fuelPricePerL(): Float
    fun setNight(night: Boolean)
    fun guestOn(): Boolean
    /** Guest mode only makes sense once a PIN is saved (on the phone). */
    fun hasGuestPin(): Boolean
    fun setGuest(on: Boolean)
    /** No read-aloud and no message banner until the car parks. */
    fun silenceMessagesUntilParked()

    enum class Place { HOME, WORK }
}
