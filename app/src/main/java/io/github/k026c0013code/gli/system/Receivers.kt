package io.github.k026c0013code.gli.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.k026c0013code.gli.GliApplication
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.system.alarm.AndroidAlarmScheduler
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs a reconcile off the main thread within the receiver's time budget.
 * Receivers stay thin: they never decide the lock state themselves (FR-003: re-evaluate, do not trust the event).
 */
internal fun BroadcastReceiver.reconcileAsync(context: Context, trigger: ReconcileTrigger) {
    val container = (context.applicationContext as GliApplication).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            withTimeoutOrNull(RECEIVER_BUDGET_MS) { container.coordinator.reconcile(trigger) }
        } finally {
            pending.finish()
        }
    }
}

private const val RECEIVER_BUDGET_MS = 9_000L

/** The one-shot boundary alarm. */
class BoundaryAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AndroidAlarmScheduler.ACTION_BOUNDARY) {
            reconcileAsync(context, ReconcileTrigger.ALARM)
        }
    }
}

/** System events after which the schedule must be re-evaluated and the alarm re-registered (FR-004, FR-009). */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> ReconcileTrigger.BOOT
            Intent.ACTION_MY_PACKAGE_REPLACED -> ReconcileTrigger.PACKAGE_REPLACED
            Intent.ACTION_TIME_CHANGED -> ReconcileTrigger.TIME_CHANGE
            Intent.ACTION_TIMEZONE_CHANGED -> ReconcileTrigger.TIMEZONE_CHANGE
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> ReconcileTrigger.PERMISSION_CHANGE
            else -> return
        }
        reconcileAsync(context, trigger)
    }
}
