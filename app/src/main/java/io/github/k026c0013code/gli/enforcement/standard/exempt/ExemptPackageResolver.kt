package io.github.k026c0013code.gli.enforcement.standard.exempt

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/**
 * Packages that must never be covered (FR-006, ADR-007). Resolved at runtime on the device — never a hard-coded
 * list of vendor apps. A few AOSP *platform* packages are included only if they are installed system apps.
 */
data class ExemptPackages(
    /** Always allowed: phone, clock, system UI, telecom. */
    val allowed: Set<String>,
    /** Ignored entirely (do not change the "current foreground"): IMEs and GLI itself. */
    val neutral: Set<String>,
    /**
     * System UI surfaces (heads-up, shade, quick settings) that sit *above* apps and the overlay and disappear
     * without a new foreground event. They must neither hide the overlay nor become "the foreground app",
     * otherwise dismissing a heads-up would leave the blocked app uncovered (found in Phase 5 testing).
     */
    val transient: Set<String>,
    val dialer: String?,
    val clock: String?,
)

class ExemptPackageResolver(context: Context) {

    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    @Volatile private var cached: ExemptPackages? = null

    fun get(): ExemptPackages = cached ?: resolve().also { cached = it }

    /** Call when packages or default apps may have changed. */
    fun invalidate() {
        cached = null
    }

    private fun resolve(): ExemptPackages {
        val dialer = appContext.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val dialResolvers = resolveActivities(Intent(Intent.ACTION_DIAL))
        val clock = resolveDefault(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        val clockResolvers = resolveActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        // Settings stays reachable until safe-mode recovery is verified on the device (Q-3).
        val settings = resolveDefault(Intent(Settings.ACTION_SETTINGS))

        val platform = PLATFORM_PACKAGES.filter { isInstalledSystemApp(it) }

        val allowed = buildSet {
            dialer?.let(::add)
            addAll(dialResolvers)
            clock?.let(::add)
            addAll(clockResolvers)
            settings?.let(::add)
            addAll(platform)
        }
        val imes = appContext.getSystemService(InputMethodManager::class.java)
            ?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
        return ExemptPackages(
            allowed = allowed - SYSTEM_UI,
            neutral = imes + appContext.packageName,
            transient = setOf(SYSTEM_UI).filter { isInstalledSystemApp(it) }.toSet(),
            dialer = dialer,
            clock = clock ?: clockResolvers.firstOrNull(),
        )
    }

    private fun resolveDefault(intent: Intent): String? =
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            ?.takeIf { it != "android" } // "android" = the chooser, i.e. no default

    private fun resolveActivities(intent: Intent): Set<String> =
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).mapTo(mutableSetOf()) {
            it.activityInfo.packageName
        }

    private fun isInstalledSystemApp(pkg: String): Boolean = try {
        val info = pm.getApplicationInfo(pkg, 0)
        info.flags and ApplicationInfo.FLAG_SYSTEM != 0
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val SYSTEM_UI = "com.android.systemui"

        /**
         * AOSP platform components (not vendor apps): System UI (status bar, keyguard, emergency affordances),
         * telephony (emergency dialer, call UI plumbing) and telecom. Kept only when present as system apps.
         */
        val PLATFORM_PACKAGES = listOf("com.android.systemui", "com.android.phone", "com.android.server.telecom")
    }
}
