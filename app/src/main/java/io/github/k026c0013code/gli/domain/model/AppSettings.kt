package io.github.k026c0013code.gli.domain.model

import java.time.Instant

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val lastReconcileAt: Instant? = null,
    /** Last observed state, used only to record transitions once (events must not duplicate). */
    val lastKnown: LastKnownState = LastKnownState(),
)

data class LastKnownState(
    val lockRequired: Boolean? = null,
    val exactAlarmGranted: Boolean? = null,
    val accessibilityConnected: Boolean? = null,
    /** When the current boundary alarm is due, for diagnostics. */
    val alarmAt: Instant? = null,
    val alarmExact: Boolean? = null,
)
