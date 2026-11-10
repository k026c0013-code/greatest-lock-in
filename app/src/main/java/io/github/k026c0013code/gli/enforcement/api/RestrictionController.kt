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
