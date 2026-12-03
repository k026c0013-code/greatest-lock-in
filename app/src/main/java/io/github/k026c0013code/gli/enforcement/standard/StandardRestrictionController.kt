package io.github.k026c0013code.gli.enforcement.standard

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.api.RestrictionCapabilities
import io.github.k026c0013code.gli.enforcement.api.ReadyCheck
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import io.github.k026c0013code.gli.enforcement.standard.accessibility.A11yRebinder
import io.github.k026c0013code.gli.enforcement.standard.accessibility.GliAccessibilityService
import java.lang.ref.WeakReference
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the coordinator last asked for. Survives service reconnects (the service re-applies it on connect). */
data class DesiredLock(val required: Boolean, val until: Instant?)

/**
 * Standard (best-effort) restriction via the accessibility service (ADR-006).
 *
 * The OS binds the service. This controller stores the desired state and, when the service is connected, asks
 * it to apply that state. The one exception: if the user has the service switched on but the OS is not running
 * it, [ensureReady] switches GLI's entry off and on again (ADR-016, needs WRITE_SECURE_SETTINGS).
 */
class StandardRestrictionController(context: Context) : RestrictionController {

    private val appContext = context.applicationContext
    private val component = ComponentName(appContext, GliAccessibilityService::class.java)

    private val _desired = MutableStateFlow(DesiredLock(false, null))
    val desired: StateFlow<DesiredLock> = _desired.asStateFlow()

    private val health = MutableStateFlow(EnforcementState.NOT_APPLICABLE)

    @Volatile private var serviceRef: WeakReference<GliAccessibilityService>? = null

    override val mode: EnforcementMode = EnforcementMode.STANDARD

    private val connected = MutableStateFlow(false)

    val isConnected: Boolean get() = connected.value && serviceRef?.get() != null

    private val rebinder = A11yRebinder(appContext, component)

    /** Whether automatic recovery is possible (WRITE_SECURE_SETTINGS granted over adb). */
    fun canSelfHeal(): Boolean = rebinder.canRebind()

    @Volatile private var lastRebindAt = Long.MIN_VALUE / 2

    /** Whether the user has switched the service on in Settings (independent of whether it is bound). */
    fun isEnabledInSettings(): Boolean {
        val enabled = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    fun attach(service: GliAccessibilityService) {
        serviceRef = WeakReference(service)
        connected.value = true
    }

    fun detach(service: GliAccessibilityService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
            connected.value = false
        }
    }

    override suspend fun ensureReady(): ReadyCheck {
        // A rebind cut off by process death left GLI's entry removed: put it back first.
        rebinder.repairIfInterrupted()
        if (!isEnabledInSettings() || isConnected) return ReadyCheck.NOT_NEEDED
        // The process may have just been started (alarm, boot): give the OS a moment to bind on its own.
        if (awaitConnected(CONNECT_GRACE_MS)) return ReadyCheck.NOT_NEEDED
        if (!rebinder.canRebind()) return ReadyCheck.NO_PERMISSION
        val now = SystemClock.elapsedRealtime()
        if (now - lastRebindAt < MIN_REBIND_INTERVAL_MS) return ReadyCheck.BACKED_OFF
        lastRebindAt = now
        if (!rebinder.rebind()) return ReadyCheck.FAILED
        // The OS now binds the service; its onServiceConnected triggers its own reconcile. Wait only briefly so
        // the status is fresh when it is fast, and stay well inside a receiver's budget when it is slow
        // (measured on the emulator: a cold debug build took >5 s and the whole reconcile was cancelled).
        awaitConnected(REBIND_WAIT_MS)
        return ReadyCheck.RECOVERED
    }

    private suspend fun awaitConnected(ms: Long): Boolean =
        withTimeoutOrNull(ms) { connected.first { it } } != null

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

    private companion object {
        // Grace + rebind gap (0.8 s) + wait stays under a receiver's 9 s budget.
        const val CONNECT_GRACE_MS = 2_000L
        const val REBIND_WAIT_MS = 1_500L
        const val MIN_REBIND_INTERVAL_MS = 60_000L
    }
}
