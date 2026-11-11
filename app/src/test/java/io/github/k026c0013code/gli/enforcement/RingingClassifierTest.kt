package io.github.k026c0013code.gli.enforcement

import android.media.AudioAttributes
import android.media.AudioManager
import io.github.k026c0013code.gli.enforcement.standard.accessibility.RingingClassifier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android constants are compile-time ints, so this runs on the plain JVM. */
class RingingClassifierTest {
    @Test fun `incoming call ringing is critical`() =
        assertTrue(RingingClassifier.isRinging(AudioManager.MODE_RINGTONE, emptyList()))

    @Test fun `sounding alarm is critical`() =
        assertTrue(RingingClassifier.isRinging(AudioManager.MODE_NORMAL, listOf(AudioAttributes.USAGE_ALARM)))

    @Test fun `ringtone playback is critical`() = assertTrue(
        RingingClassifier.isRinging(AudioManager.MODE_NORMAL, listOf(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)),
    )

    @Test fun `ongoing call is not critical - other apps stay blocked`() {
        assertFalse(RingingClassifier.isRinging(AudioManager.MODE_IN_CALL, emptyList()))
        assertFalse(RingingClassifier.isRinging(AudioManager.MODE_IN_COMMUNICATION, listOf(AudioAttributes.USAGE_VOICE_COMMUNICATION)))
    }

    @Test fun `music or video is not critical`() =
        assertFalse(RingingClassifier.isRinging(AudioManager.MODE_NORMAL, listOf(AudioAttributes.USAGE_MEDIA)))

    @Test fun `only started players count as playing`() {
        val idle = "AudioPlaybackConfiguration piid:127 deviceIds:[] type:android.media.MediaPlayer " +
            "u/pid:10170/2435 state:idle attr:AudioAttributes: usage=USAGE_NOTIFICATION_RINGTONE"
        assertFalse(RingingClassifier.isPlaying(idle))
        assertTrue(RingingClassifier.isPlaying(idle.replace("state:idle", "state:started")))
        assertFalse(RingingClassifier.isPlaying(idle.replace("state:idle", "state:paused")))
        assertFalse(RingingClassifier.isPlaying(idle.replace("state:idle", "state:stopped")))
    }

    @Test fun `unknown description format fails safe as playing`() =
        assertTrue(RingingClassifier.isPlaying("SomeVendorPlayer usage=USAGE_ALARM"))
}
