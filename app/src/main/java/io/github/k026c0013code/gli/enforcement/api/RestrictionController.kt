package io.github.k026c0013code.gli.enforcement.api

import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import java.time.Instant
import kotlinx.coroutines.flow.StateFlow

/**
 * A restriction mechanism (standard accessibility overlay, or Device Owner lock task).
 *
 * Callers *declare* whether a lock is required; the controller applies it when it can. It does not start or
 * stop OS-bound services (an AccessibilityService is bound by the OS, not by us) — see docs/ARCHITECTURE.md §3.
 */
interface RestrictionController {
    val mode: EnforcementMode

    fun capabilities(): RestrictionCapabilities

    /** Idempotent: calling twice with the same arguments has no further effect. */
    suspend fun setLockRequired(required: Boolean, until: Instant?): ApplyResult

    fun observeHealth(): StateFlow<EnforcementState>

    /**
     * Makes the mechanism usable again if the OS dropped it (e.g. re-binds an accessibility service that is
     * switched on but not running). Called by the coordinator before every evaluation. Default: nothing to do.
     */
    suspend fun ensureReady(): ReadyCheck = ReadyCheck.NOT_NEEDED
}

enum class ReadyCheck {
    /** Already usable, or not switched on by the user (then there is nothing we may do). */
    NOT_NEEDED,
    /** Was dropped by the OS; a restart was issued (the reconnect itself is logged as A11Y_CONNECTED). */
    RECOVERED,
    /** Was dropped and the restart could not be issued (the platform refused the write). */
    FAILED,
    /** Dropped, and self-healing is not permitted (WRITE_SECURE_SETTINGS not granted). */
    NO_PERMISSION,
    /** Dropped; a recovery was tried very recently, so this call did not try again. */
    BACKED_OFF,
}

data class RestrictionCapabilities(
    val mode: EnforcementMode,
    val available: Boolean,
    val missing: Set<DegradationReason>,
)

sealed interface ApplyResult {
    data object Applied : ApplyResult
    data class NotApplied(val reasons: Set<DegradationReason>) : ApplyResult
    data class Failed(val errorCode: String) : ApplyResult
}
