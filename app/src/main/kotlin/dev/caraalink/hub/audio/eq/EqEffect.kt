package dev.caraalink.hub.audio.eq

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.util.Log

/**
 * The equalizer on one audio session: a stereo DynamicsProcessing (10-band pre-EQ, input gain, output limiter)
 * plus a Virtualizer for surround where the phone has one. [create] returns null when the phone refuses the
 * session (common for session 0 on some phones); callers fall back to other targets.
 */
internal class EqEffect private constructor(
    val session: Int,
    private val dynamics: DynamicsProcessing,
    private val virtualizer: Virtualizer?,
) {
    val hasSurround: Boolean get() = virtualizer != null

    fun apply(plan: EqPlan) = runCatching {
        dynamics.setInputGainAllChannelsTo(plan.inputGainDb)
        for (ch in 0 until CHANNELS) {
            val gains = if (ch == 0) plan.leftDb else plan.rightDb
            for (i in 0 until EqBands.COUNT) {
                dynamics.setPreEqBandByChannelIndex(ch, i, DynamicsProcessing.EqBand(true, EqBands.cutoffHz(i), gains[i]))
            }
        }
        dynamics.enabled = plan.enabled
        virtualizer?.let { v ->
            if (v.strengthSupported) v.setStrength(plan.surroundStrength.coerceIn(0, 1000).toShort())
            v.enabled = plan.enabled && plan.surroundStrength > 0
        }
    }.onFailure { Log.w(TAG, "apply on session $session failed: ${it.message}") }

    fun release() {
        runCatching { dynamics.enabled = false; dynamics.release() }
        runCatching { virtualizer?.release() }
    }

    companion object {
        private const val TAG = "HubEq"
        private const val CHANNELS = 2
        /** Our effect goes after other apps' default effects but doesn't fight a system EQ for control. */
        private const val PRIORITY = 0

        fun create(session: Int): EqEffect? {
            val dynamics = runCatching { DynamicsProcessing(PRIORITY, session, config()) }
                .onFailure { Log.w(TAG, "DynamicsProcessing refused for session $session: ${it.message}") }
                .getOrNull() ?: return null
            val virtualizer = runCatching { Virtualizer(PRIORITY, session) }
                .onFailure { Log.i(TAG, "no Virtualizer for session $session: ${it.message}") }
                .getOrNull()
            Log.i(TAG, "attached to session $session (surround=${virtualizer != null})")
            return EqEffect(session, dynamics, virtualizer)
        }

        private fun config(): DynamicsProcessing.Config =
            DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, CHANNELS,
                true, EqBands.COUNT, // pre-EQ: the graphic EQ
                false, 0, // multiband compressor: unused
                false, 0, // post-EQ: unused
                true, // limiter: keeps boosted curves from clipping
            ).build().apply {
                setLimiterAllChannelsTo(
                    DynamicsProcessing.Limiter(true, true, 0, LIMITER_ATTACK_MS, LIMITER_RELEASE_MS, LIMITER_RATIO, LIMITER_THRESHOLD_DB, 0f),
                )
            }

        private const val LIMITER_ATTACK_MS = 1f
        private const val LIMITER_RELEASE_MS = 60f
        private const val LIMITER_RATIO = 10f
        private const val LIMITER_THRESHOLD_DB = -1f
    }
}
