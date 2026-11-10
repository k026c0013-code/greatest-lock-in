package io.github.k026c0013code.gli.enforcement

import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.deviceowner.DeviceOwnerRestrictionController
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DeviceOwnerRestrictionControllerTest {

    private val controller = DeviceOwnerRestrictionController()

    @Test
    fun `placeholder reports itself unavailable`() {
        val caps = controller.capabilities()
        assertEquals(EnforcementMode.DEVICE_OWNER, caps.mode)
        assertFalse(caps.available)
        assertEquals(setOf(DegradationReason.DEVICE_OWNER_NOT_PROVISIONED), caps.missing)
    }

    @Test
    fun `placeholder never applies a lock`() = runTest {
        val result = controller.setLockRequired(required = true, until = null)
        assertEquals(ApplyResult.NotApplied(setOf(DegradationReason.DEVICE_OWNER_NOT_PROVISIONED)), result)
        assertEquals(EnforcementState.NOT_APPLICABLE, controller.observeHealth().value)
    }
}
