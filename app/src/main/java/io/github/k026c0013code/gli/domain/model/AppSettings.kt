package io.github.k026c0013code.gli.domain.model

import java.time.Instant

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val lastReconcileAt: Instant? = null,
)
