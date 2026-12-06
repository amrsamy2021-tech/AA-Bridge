package dev.caraalink.hub.voice

import dev.caraalink.hub.core.HubScreen
import dev.caraalink.hub.core.MediaCmd

/** What the driver asked for, as the fixed (no-AI) Egyptian command set understands it. */
sealed interface VoiceCommand {
    data object GoHome : VoiceCommand
    data object GoWork : VoiceCommand
    /** Drive to a place by name ("وديني مدينة نصر"), or the nearest of a kind ("أقرب بنزينة") when [nearby]. */
    data class Navigate(val query: String, val nearby: Boolean = false) : VoiceCommand
    /** A fill by money or by litres; both null when no amount was heard. */
    data class LogFuel(val egp: Double?, val liters: Double?) : VoiceCommand
    data object WhereParked : VoiceCommand
    data object NextPrayer : VoiceCommand
    data object ReadMessages : VoiceCommand
    /** Reply to the last message: [text], or the car's position when [location]. Always confirmed first. */
    data class Reply(val text: String?, val location: Boolean = false) : VoiceCommand
    data object SilenceMessages : VoiceCommand
    data object MarkRadar : VoiceCommand
    data object MarkBump : VoiceCommand
    data class Theme(val night: Boolean) : VoiceCommand
    data class Media(val cmd: MediaCmd) : VoiceCommand
    data object Adhkar : VoiceCommand
    data class Open(val screen: HubScreen) : VoiceCommand
    data object OpenAndroidAuto : VoiceCommand
    data object WhatTime : VoiceCommand
    data object MySpeed : VoiceCommand
    data object GuestOn : VoiceCommand
    data object Call : VoiceCommand
    data object Help : VoiceCommand
    data object Yes : VoiceCommand
    data object No : VoiceCommand
    data object Cancel : VoiceCommand
    data class Unknown(val heard: String) : VoiceCommand
}
