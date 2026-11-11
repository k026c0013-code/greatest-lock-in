package io.github.k026c0013code.gli.enforcement.standard.accessibility

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.AlarmClock
import android.view.accessibility.AccessibilityEvent
import io.github.k026c0013code.gli.GliApplication
import io.github.k026c0013code.gli.MainActivity
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.domain.usecase.ScheduleCoordinator
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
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

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // Never draw over the lock screen: the keyguard's emergency-call affordance must stay usable.
                Intent.ACTION_SCREEN_OFF -> overlay.hide()
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    lateBoundaryCheck(force = true)
                    applyDesired()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = LockOverlayController(this, onOpenPhone = ::openPhone, onOpenClock = ::openClock)
        container.standardRestriction.attach(this)
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
        )
        container.appScope.launch { container.coordinator.reconcile(ReconcileTrigger.A11Y_CONNECTED) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Our own overlay also produces events: only GLI's real UI counts as "GLI is in front" (no loop).
            if (event.className?.toString() != MainActivity::class.java.name) return
        } else if (pkg in container.exemptResolver.get().neutral) {
            return
        }
        foreground = pkg
        lateBoundaryCheck(force = false)
        applyDesired()
    }

    /** Applies the coordinator's desired state to the overlay. Main thread. Idempotent. */
    fun applyDesired(): ApplyResult {
        if (!::overlay.isInitialized) return ApplyResult.NotApplied(emptySet())
        val desired = container.standardRestriction.desired.value
        val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val fg = foreground
        val exempt = container.exemptResolver.get().allowed + packageName
        val shouldCover = desired.required && !keyguardLocked && (fg == null || fg !in exempt)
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

    private fun openPhone() = launch(Intent(Intent.ACTION_DIAL))

    private fun openClock() = launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    private fun launch(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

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

    private fun disconnect() {
        if (disconnected) return
        disconnected = true
        if (::overlay.isInitialized) overlay.hide()
        runCatching { unregisterReceiver(screenReceiver) }
        container.standardRestriction.detach(this)
        container.appScope.launch { container.coordinator.reconcile(ReconcileTrigger.A11Y_DISCONNECTED) }
    }
}
