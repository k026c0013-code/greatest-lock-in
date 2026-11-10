package io.github.k026c0013code.gli.enforcement.deviceowner

import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.api.RestrictionCapabilities
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Extension point for the Device Owner + Lock Task mode (Phases 8–10).
 *
 * Until Phase 9 this never touches DevicePolicyManager and always reports itself as unavailable,
 * so the app behaves identically whether or not this class exists (ADR-010).
 */
class DeviceOwnerRestrictionController : RestrictionController {

    override val mode: EnforcementMode = EnforcementMode.DEVICE_OWNER

    private val health = MutableStateFlow(EnforcementState.NOT_APPLICABLE)

    override fun capabilities(): RestrictionCapabilities = RestrictionCapabilities(
        mode = mode,
        available = false,
        missing = setOf(DegradationReason.DEVICE_OWNER_NOT_PROVISIONED),
    )

    override suspend fun setLockRequired(required: Boolean, until: Instant?): ApplyResult =
        ApplyResult.NotApplied(setOf(DegradationReason.DEVICE_OWNER_NOT_PROVISIONED))

    override fun observeHealth(): StateFlow<EnforcementState> = health.asStateFlow()
}
