package io.github.k026c0013code.gli.enforcement.standard

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.api.RestrictionCapabilities
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import io.github.k026c0013code.gli.enforcement.standard.accessibility.GliAccessibilityService
import java.lang.ref.WeakReference
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** What the coordinator last asked for. Survives service reconnects (the service re-applies it on connect). */
data class DesiredLock(val required: Boolean, val until: Instant?)

/**
 * Standard (best-effort) restriction via the accessibility service (ADR-006).
 *
 * The OS binds the service; this controller never starts or stops it. It only stores the desired state and,
 * when the service is connected, asks it to apply that state.
 */
class StandardRestrictionController(context: Context) : RestrictionController {

    private val appContext = context.applicationContext
    private val component = ComponentName(appContext, GliAccessibilityService::class.java)

    private val _desired = MutableStateFlow(DesiredLock(false, null))
    val desired: StateFlow<DesiredLock> = _desired.asStateFlow()

    private val health = MutableStateFlow(EnforcementState.NOT_APPLICABLE)

    @Volatile private var serviceRef: WeakReference<GliAccessibilityService>? = null

    override val mode: EnforcementMode = EnforcementMode.STANDARD

    val isConnected: Boolean get() = serviceRef?.get() != null

    /** Whether the user has switched the service on in Settings (independent of whether it is bound). */
    fun isEnabledInSettings(): Boolean {
        val enabled = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    fun attach(service: GliAccessibilityService) {
        serviceRef = WeakReference(service)
    }

    fun detach(service: GliAccessibilityService) {
        if (serviceRef?.get() === service) serviceRef = null
    }

    /**
     * Called by MainActivity.onResume. The accessibility event for our own activity is not always delivered
     * (e.g. the service connected while GLI was already in front), so GLI tells the service directly.
     */
    fun onOwnUiResumed() {
        ownUiResumed = true
        serviceRef?.get()?.onOwnUiResumed()
    }

    fun onOwnUiPaused() {
        ownUiResumed = false
    }

    /** True while GLI's activity is resumed; read by the service when it (re)connects. */
    @Volatile var ownUiResumed: Boolean = false
        private set

    override fun capabilities(): RestrictionCapabilities {
        val missing = buildSet {
            if (!isEnabledInSettings()) add(DegradationReason.ACCESSIBILITY_DISABLED)
            else if (!isConnected) add(DegradationReason.ACCESSIBILITY_NOT_CONNECTED)
        }
        return RestrictionCapabilities(mode, missing.isEmpty(), missing)
    }

    override suspend fun setLockRequired(required: Boolean, until: Instant?): ApplyResult {
        _desired.value = DesiredLock(required, until)
        val service = serviceRef?.get()
        if (service == null) {
            health.value = if (required) EnforcementState.DEGRADED else EnforcementState.NOT_APPLICABLE
            return ApplyResult.NotApplied(capabilities().missing.ifEmpty { setOf(DegradationReason.ACCESSIBILITY_NOT_CONNECTED) })
        }
        val result = withContext(Dispatchers.Main) { service.applyDesired() }
        health.value = when {
            result !is ApplyResult.Applied -> EnforcementState.DEGRADED
            required -> EnforcementState.ACTIVE
            else -> EnforcementState.READY
        }
        return result
    }

    override fun observeHealth(): StateFlow<EnforcementState> = health.asStateFlow()
}
