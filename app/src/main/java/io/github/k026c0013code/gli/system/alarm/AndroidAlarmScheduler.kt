package io.github.k026c0013code.gli.system.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.k026c0013code.gli.domain.port.AlarmPort
import io.github.k026c0013code.gli.domain.port.AlarmResult
import io.github.k026c0013code.gli.system.BoundaryAlarmReceiver
import java.time.Instant

/**
 * Registers the single boundary alarm (ADR-005).
 *
 * Identity is fixed (same component, action and request code), so every call *replaces* the previous alarm:
 * there can never be two GLI alarms at once (FR-003, G-7).
 */
class AndroidAlarmScheduler(context: Context) : AlarmPort {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    override fun scheduleAt(at: Instant): AlarmResult {
        val pi = pendingIntent()
        return try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
                AlarmResult.Exact(at)
            } else {
                // Without the permission an inexact alarm is the best we can do; the UI reports DEGRADED.
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
                AlarmResult.Inexact(at)
            }
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call.
            AlarmResult.Failed("SECURITY_EXCEPTION")
        } catch (e: IllegalStateException) {
            // e.g. per-app alarm limit reached.
            AlarmResult.Failed("ILLEGAL_STATE")
        }
    }

    override fun cancel(): AlarmResult {
        alarmManager.cancel(pendingIntent())
        return AlarmResult.Cancelled
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        REQUEST_CODE,
        Intent(appContext, BoundaryAlarmReceiver::class.java).setAction(ACTION_BOUNDARY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_BOUNDARY = "io.github.k026c0013code.gli.action.BOUNDARY"
        private const val REQUEST_CODE = 1001
    }
}
