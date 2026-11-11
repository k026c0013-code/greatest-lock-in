package io.github.k026c0013code.gli.enforcement.standard.accessibility

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import io.github.k026c0013code.gli.GliApplication
import io.github.k026c0013code.gli.MainActivity
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.domain.usecase.ScheduleCoordinator
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.standard.CoverPolicy
import io.github.k026c0013code.gli.enforcement.standard.overlay.LockOverlayController
import kotlinx.coroutines.launch

/**
 * Foreground-app detection for the standard (best-effort) mode — FR-005, docs/SECURITY_AND_PRIVACY.md §2.
 *
 * Privacy: only `AccessibilityEvent.packageName` (and, for GLI's own events, the class name) is read, kept in
 * memory, never logged or stored. `canRetrieveWindowContent=false`: no node tree, text or screenshots.
 */
class GliAccessibilityService : AccessibilityService() {

    private val container get() = (application as GliApplication).container
    private lateinit var overlay: LockOverlayController

    /** Last package that came to the foreground (memory only). Null = unknown (e.g. right after connect). */
    private var foreground: String? = null
    private var lastLateCheckMs = 0L

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var safetyAudio: SafetyAudioMonitor

    /** After a System UI surface (heads-up, shade) appears the overlay steps aside until this time. */
    private var suspendedUntilMs = 0L
    private val reapply = Runnable { applyDesired() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // Power menu (shutdown / restart / emergency) must never be covered: it is drawn by the system
                // below the accessibility-overlay layer and produces no window event we can rely on (found
                // 2026-11-11). The platform announces it with reason "globalactions".
                @Suppress("DEPRECATION")
                Intent.ACTION_CLOSE_SYSTEM_DIALOGS -> if (intent.getStringExtra("reason") == "globalactions") {
                    suspendFor(POWER_MENU_SUSPEND_MS)
                }
                // Never draw over the lock screen: the keyguard's emergency-call affordance must stay usable.
                Intent.ACTION_SCREEN_OFF -> overlay.hide()
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    // The default phone app may have changed while the screen was off: re-resolve lazily.
                    container.exemptResolver.invalidate()
                    lateBoundaryCheck(force = true)
                    applyDesired()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = LockOverlayController(this, useApplicationOverlay = { Settings.canDrawOverlays(this) }, onOpenEmergency = ::openEmergency, onOpenPhone = ::openPhone)
        safetyAudio = SafetyAudioMonitor(this, handler) { applyDesired() }.also { it.start() }
        container.standardRestriction.attach(this)
        // Connected while GLI itself is in front: no window event will tell us, so use the activity's flag.
        if (container.standardRestriction.ownUiResumed) foreground = packageName
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                @Suppress("DEPRECATION")
                addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            },
            // Not exported: only the system can deliver these, so another app cannot fake "globalactions" to lift the lock.
            RECEIVER_NOT_EXPORTED,
        )
        container.appScope.launch { container.coordinator.reconcile(ReconcileTrigger.A11Y_CONNECTED) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Our own overlay also produces events: only GLI's real UI counts as "GLI is in front" (no loop).
            if (event.className?.toString() != MainActivity::class.java.name) return
        } else {
            val exempt = container.exemptResolver.get()
            if (pkg in exempt.neutral) return
            if (pkg in exempt.transient) {
                // System UI (shade, heads-up, power menu) never changes "the foreground app".
                // With the application-overlay type it is drawn above our window anyway; only the accessibility
                // fallback, which would cover it, needs to step aside for a while.
                if (!overlay.isBelowSystemUi && !Settings.canDrawOverlays(this)) suspendFor(TRANSIENT_SUSPEND_MS)
                return
            }
        }
        foreground = pkg
        lateBoundaryCheck(force = false)
        applyDesired()
    }

    /** Steps the overlay aside for [ms] (never shortens an existing suspension), then re-checks. */
    private fun suspendFor(ms: Long) {
        suspendedUntilMs = maxOf(suspendedUntilMs, SystemClock.uptimeMillis() + ms)
        handler.removeCallbacks(reapply)
        handler.postAtTime(reapply, suspendedUntilMs + 100)
        applyDesired()
    }

    /** GLI's own activity is in front (main thread). */
    fun onOwnUiResumed() {
        foreground = packageName
        applyDesired()
    }

    /** Applies the coordinator's desired state to the overlay. Main thread. Idempotent. */
    fun applyDesired(): ApplyResult {
        if (!::overlay.isInitialized) return ApplyResult.NotApplied(emptySet())
        val desired = container.standardRestriction.desired.value
        val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val shouldCover = CoverPolicy.shouldCover(
            CoverPolicy.Input(
                lockRequired = desired.required,
                keyguardLocked = keyguardLocked,
                // Safety first: never cover while a call is ringing or an alarm is sounding (D-5).
                safetyCritical = ::safetyAudio.isInitialized && safetyAudio.isSafetyCritical(),
                suspendedForSystemUi = SystemClock.uptimeMillis() < suspendedUntilMs,
                foreground = foreground,
                allowed = container.exemptResolver.get().allowed + packageName,
            ),
        )
        if (!shouldCover) {
            overlay.hide()
            return ApplyResult.Applied
        }
        return if (overlay.show(desired.until)) {
            ApplyResult.Applied
        } else {
            ApplyResult.Failed(ScheduleCoordinator.OVERLAY_FAILED)
        }
    }

    /** If a boundary has passed but no alarm arrived (Doze, OEM killing), re-evaluate. Event-driven, not polling. */
    private fun lateBoundaryCheck(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastLateCheckMs < 30_000) return
        lastLateCheckMs = now
        val boundary = container.coordinator.status.value?.nextBoundary ?: return
        if (now >= boundary.toEpochMilli()) {
            container.appScope.launch { container.coordinator.reconcile(ReconcileTrigger.LATE_BOUNDARY) }
        }
    }

    /** Emergency dialer first; if a vendor build lacks it, fall back to the normal dialer (110/119 still work). */
    private fun openEmergency() {
        if (!launch(container.exemptResolver.emergencyDialerIntent())) launch(Intent(Intent.ACTION_DIAL))
    }

    private fun openPhone() = launch(Intent(Intent.ACTION_DIAL))

    private fun launch(intent: Intent): Boolean =
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private var disconnected = false

    private companion object {
        const val TRANSIENT_SUSPEND_MS = 8_000L
        const val POWER_MENU_SUSPEND_MS = 30_000L
    }

    private fun disconnect() {
        if (disconnected) return
        disconnected = true
        handler.removeCallbacks(reapply)
        if (::safetyAudio.isInitialized) safetyAudio.stop()
        if (::overlay.isInitialized) overlay.hide()
        runCatching { unregisterReceiver(screenReceiver) }
        container.standardRestriction.detach(this)
        container.appScope.launch { container.coordinator.reconcile(ReconcileTrigger.A11Y_DISCONNECTED) }
    }
}
