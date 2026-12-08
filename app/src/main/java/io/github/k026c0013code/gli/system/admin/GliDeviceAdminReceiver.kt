package io.github.k026c0013code.gli.system.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Uninstall guard only (ADR-017): while GLI is an active device admin, the OS refuses to uninstall it until the
 * admin is switched off in Settings — and Settings is blocked during a lock. Declares NO policies (empty
 * `uses-policies`), so it cannot lock, wipe or change anything on the device. This is not Device Owner.
 */
class GliDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "オフにすると Greatest Lock-in を削除できるようになります。スケジュールは削除するとリセットされます。"

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, GliDeviceAdminReceiver::class.java)

        fun isActive(ctx: Context): Boolean =
            ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(ctx))

        fun requestIntent(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(ctx))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "うっかり削除してスケジュールがリセットされるのを防ぎます。端末を操作・消去する権限は使いません。",
            )

        /** GLI may always remove its own admin; the UI only offers it outside a lock. */
        fun deactivate(ctx: Context) {
            ctx.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(component(ctx))
        }
    }
}
