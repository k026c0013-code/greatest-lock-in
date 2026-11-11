package io.github.k026c0013code.gli.enforcement.standard.accessibility

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import java.util.concurrent.Executor

/**
 * Detects "something is ringing" — an incoming call or a sounding alarm — without any permission (D-5).
 *
 * While ringing, the overlay is never shown: incoming-call and alarm heads-ups are drawn by System UI and an
 * accessibility overlay can cover them (R-025). An *ongoing* call is not treated as critical: the in-call
 * screen belongs to the phone app, which is always allowed, so other apps stay blocked during a call
 * (user decision 2026-11-11: "電話だけ").
 *
 * Uses only AudioManager.getMode() and active playback *usages* (no package names, no content).
 */
class SafetyAudioMonitor(context: Context, private val handler: Handler, private val onChange: () -> Unit) {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val executor = Executor { handler.post(it) }

    private val modeListener = AudioManager.OnModeChangedListener { onChange() }
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) = onChange()
    }

    fun start() {
        audio.addOnModeChangedListener(executor, modeListener)
        audio.registerAudioPlaybackCallback(playbackCallback, handler)
    }

    fun stop() {
        runCatching { audio.removeOnModeChangedListener(modeListener) }
        runCatching { audio.unregisterAudioPlaybackCallback(playbackCallback) }
    }

    fun isSafetyCritical(): Boolean = RingingClassifier.isRinging(
        audio.mode,
        audio.activePlaybackConfigurations
            .filter { RingingClassifier.isPlaying(it.toString()) }
            .map { it.audioAttributes.usage },
    )
}

/** Pure classification so the rule is unit-tested. */
object RingingClassifier {
    private val RINGING_MODES = setOf(AudioManager.MODE_RINGTONE, AudioManager.MODE_CALL_SCREENING)
    private val RINGING_USAGES = setOf(AudioAttributes.USAGE_ALARM, AudioAttributes.USAGE_NOTIFICATION_RINGTONE)

    /** @param playbackUsages usages of players that are actually playing (see [isPlaying]). */
    fun isRinging(mode: Int, playbackUsages: List<Int>): Boolean =
        mode in RINGING_MODES || playbackUsages.any { it in RINGING_USAGES }

    /**
     * Whether a player is actually playing. The SDK exposes no player state, and apps keep *idle* players
     * around (the phone app prepares an idle ringtone player as soon as it is opened — counting it made the
     * lock silently stop working, found 2026-11-11). AOSP's toString() prints "state:started" for playing
     * players. If the format is unrecognised we assume "playing": the safe failure is to not cover.
     */
    fun isPlaying(description: String): Boolean {
        val state = STATE.find(description)?.groupValues?.get(1) ?: return true
        return state == "started"
    }

    private val STATE = Regex("\\bstate:([a-z]+)")
}
