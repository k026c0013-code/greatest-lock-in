package io.github.k026c0013code.gli.system.permission

import android.app.AlarmManager
import android.content.Context
import android.provider.Settings
import io.github.k026c0013code.gli.domain.port.CapabilityPort
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.state.CapabilitySnapshot
import kotlinx.coroutines.flow.first

/**
 * Reads real platform state each time (never cached), so a revoked permission is noticed on the next reconcile.
 * Accessibility state is supplied by the enforcement layer (Phase 5); until then it reports "not enabled".
 */
class AndroidCapabilityPort(
    context: Context,
    private val settings: SettingsRepository,
    private val accessibilityEnabled: () -> Boolean = { false },
    private val accessibilityConnected: () -> Boolean = { false },
) : CapabilityPort {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    fun canScheduleExactAlarms(): Boolean = alarmManager.canScheduleExactAlarms()

    override suspend fun snapshot(): CapabilitySnapshot = CapabilitySnapshot(
        exactAlarmGranted = canScheduleExactAlarms(),
        accessibilityEnabled = accessibilityEnabled(),
        accessibilityConnected = accessibilityConnected(),
        onboardingCompleted = settings.settings.first().onboardingCompleted,
        overlayPermitted = Settings.canDrawOverlays(appContext),
    )
}
