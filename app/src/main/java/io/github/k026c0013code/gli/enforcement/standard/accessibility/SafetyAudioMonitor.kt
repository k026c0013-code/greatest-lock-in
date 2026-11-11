package io.github.k026c0013code.gli.enforcement.standard.accessibility

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import java.util.concurrent.Executor

/**
 * Detects "a call is ringing / in progress, or an alarm is sounding" without any permission (FR-006, D-5).
 *
 * While this is true the overlay is never shown: incoming-call and alarm heads-ups are drawn by System UI and,
 * as found in Phase 5 testing, an accessibility overlay can cover them. Phone and alarm take precedence over
 * restriction (fail open).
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

    fun isSafetyCritical(): Boolean {
        if (audio.mode in CALL_MODES) return true
        return audio.activePlaybackConfigurations.any { it.audioAttributes.usage in CRITICAL_USAGES }
    }

    private companion object {
        val CALL_MODES = setOf(
            AudioManager.MODE_RINGTONE,
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_CALL_SCREENING,
            AudioManager.MODE_CALL_REDIRECT,
            AudioManager.MODE_COMMUNICATION_REDIRECT,
        )
        val CRITICAL_USAGES = setOf(
            AudioAttributes.USAGE_ALARM,
            AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            AudioAttributes.USAGE_VOICE_COMMUNICATION,
        )
    }
}
