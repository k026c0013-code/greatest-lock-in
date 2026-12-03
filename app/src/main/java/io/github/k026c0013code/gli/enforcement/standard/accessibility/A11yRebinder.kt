package io.github.k026c0013code.gli.enforcement.standard.accessibility

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Self-healing for "switched on in Settings, but the OS is not running it" (ADR-016, found on the Xiaomi 14T
 * 2026-11-27). HyperOS sometimes kills GLI's process and does not bind the accessibility service again; the
 * switch stays ON and only turning it off and on again helped. This class does exactly that, automatically.
 *
 * Needs WRITE_SECURE_SETTINGS, which no app can get from the UI: the user grants it once over USB with
 * `adb shell pm grant <pkg> android.permission.WRITE_SECURE_SETTINGS`. Without it [canRebind] is false and
 * nothing is written.
 *
 * Only ever *re-adds* GLI's own entry; never turns on a service the user switched off, never touches other
 * services' entries. A crash between "remove" and "add" is repaired on the next start via [repairIfInterrupted].
 */
// commit(), not apply(): the "pending" marker must be on disk BEFORE GLI's entry is removed.
@SuppressLint("ApplySharedPref", "UseKtx")
class A11yRebinder(context: Context, private val component: ComponentName) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun canRebind(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** True if a previous [rebind] was interrupted after removing GLI's entry (process died in the gap). */
    fun wasInterrupted(): Boolean = prefs.getBoolean(KEY_PENDING, false)

    /** Puts GLI's entry back if an earlier rebind was cut off. Returns true if something was repaired. */
    suspend fun repairIfInterrupted(): Boolean {
        if (!wasInterrupted() || !canRebind()) return false
        withContext(NonCancellable + Dispatchers.IO) { addSelf(currentOthers()) }
        return true
    }

    /**
     * Turns GLI's service off and on again through the secure setting, so the accessibility manager binds it
     * anew. Non-cancellable: a cancelled caller must never leave the service switched off.
     * @return false if the platform refused the write.
     */
    suspend fun rebind(): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        if (!canRebind()) return@withContext false
        val others = currentOthers()
        try {
            prefs.edit().putBoolean(KEY_PENDING, true).commit()
            Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, others.joinToString(SEP))
            // The accessibility manager reads the setting from a ContentObserver; writing "add" immediately would
            // let it see the same value twice and skip the re-bind.
            delay(GAP_MS)
            true
        } catch (e: SecurityException) {
            false
        } finally {
            addSelf(others)
        }
    }

    private fun currentOthers(): List<String> =
        Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(SEP)
            .filter { it.isNotBlank() && ComponentName.unflattenFromString(it) != component }

    private fun addSelf(others: List<String>) {
        runCatching {
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (others + component.flattenToString()).joinToString(SEP),
            )
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            prefs.edit().putBoolean(KEY_PENDING, false).commit()
        }
    }

    private companion object {
        const val PREFS = "a11y_rebinder"
        const val KEY_PENDING = "rebind_pending"
        const val SEP = ":"
        const val GAP_MS = 800L
    }
}
