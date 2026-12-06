package dev.caraalink.hub.voice

/** Voice assistant preferences that only WS8 reads (the shared ones live in HubSettings). */
object VoicePrefs {
    /** Home address, place name or "lat,lon" for «روّحني». */
    const val HOME_PLACE = "hub_voice_home_place"
    /** Work address for «وديني الشغل». */
    const val WORK_PLACE = "hub_voice_work_place"
    /** Speak answers aloud (the card always shows them). */
    const val SPEAK = "hub_voice_speak"
}
