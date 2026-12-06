package dev.caraalink.hub.guest

import dev.caraalink.hub.core.HubScreen
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Guest mode (FEATURES-v3 F13): someone else drives, so the owner's private screens are locked behind a
 * 4-digit PIN. Music, maps, video, prayer and the speedometer stay open. Pure; C-GM-1.
 */
object GuestPolicy {
    private val LOCKED = setOf(
        HubScreen.TRIPS, HubScreen.FUEL, HubScreen.MAINT, HubScreen.WALLET, HubScreen.REPORT,
        HubScreen.MESSAGES, HubScreen.PERF, HubScreen.DASHCAM,
    )

    fun allows(screen: HubScreen): Boolean = screen !in LOCKED
}

/** The PIN as stored in `hub_guest_pin_hash`: "salt:sha256(salt + pin)", both hex. Never the PIN itself. */
object GuestPin {
    const val LENGTH = 4

    fun isValid(pin: String): Boolean = pin.length == LENGTH && pin.all { it in '0'..'9' }

    fun hash(pin: String, salt: ByteArray = ByteArray(16).also(SecureRandom()::nextBytes)): String {
        require(isValid(pin)) { "PIN must be $LENGTH digits" }
        return salt.hex() + ":" + digest(salt, pin).hex()
    }

    fun matches(stored: String?, pin: String): Boolean {
        val (saltHex, hashHex) = stored?.split(':')?.takeIf { it.size == 2 } ?: return false
        val salt = saltHex.unhex() ?: return false
        val want = hashHex.unhex() ?: return false
        return MessageDigest.isEqual(want, digest(salt, pin))
    }

    private fun digest(salt: ByteArray, pin: String): ByteArray =
        MessageDigest.getInstance("SHA-256").run { update(salt); digest(pin.toByteArray()) }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private fun String.unhex(): ByteArray? =
        if (length % 2 != 0) null else runCatching { chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
}

/**
 * The PIN pad's rules: five wrong tries in a row lock the pad for 30 s. Not thread-safe; one per pad.
 * With no PIN saved there is nothing to protect, so any entry unlocks.
 */
class GuestUnlock(private val storedHash: String?, private val nowMs: () -> Long) {

    sealed interface Result {
        data object Unlocked : Result
        data class Wrong(val triesLeft: Int) : Result
        data class Wait(val seconds: Int) : Result
    }

    private var wrong = 0
    private var lockedUntil = 0L

    fun waitSeconds(): Int = ((lockedUntil - nowMs() + 999) / 1000).toInt().coerceAtLeast(0)

    fun tryPin(pin: String): Result {
        waitSeconds().takeIf { it > 0 }?.let { return Result.Wait(it) }
        if (storedHash == null || GuestPin.matches(storedHash, pin)) {
            wrong = 0
            return Result.Unlocked
        }
        wrong++
        if (wrong >= MAX_TRIES) {
            wrong = 0
            lockedUntil = nowMs() + LOCKOUT_MS
            return Result.Wait(waitSeconds())
        }
        return Result.Wrong(MAX_TRIES - wrong)
    }

    companion object {
        const val MAX_TRIES = 5
        const val LOCKOUT_MS = 30_000L
    }
}
