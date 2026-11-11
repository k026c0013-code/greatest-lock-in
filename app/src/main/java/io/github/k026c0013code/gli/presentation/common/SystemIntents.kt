package io.github.k026c0013code.gli.presentation.common

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import io.github.k026c0013code.gli.enforcement.standard.exempt.ExemptPackageResolver

/**
 * Standard Android settings screens only. Vendor (HyperOS) screens are not deep-linked because their component
 * names are unverified and change between builds (PART J); the UI explains the path in words instead.
 */
object SystemIntents {
    fun exactAlarm(ctx: Context) =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))

    fun accessibility() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun overlay(ctx: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))

    fun appDetails(ctx: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    fun batteryOptimization() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun dial() = Intent(Intent.ACTION_DIAL)

    /** Starts [intent]; returns false instead of crashing when no activity handles it on this device. */
    fun open(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/** Human-readable names of the apps that are always allowed (FR-006: show "常に許可する機能"). */
fun allowedAppLabels(ctx: Context, resolver: ExemptPackageResolver): List<String> {
    val pm = ctx.packageManager
    val e = resolver.get()
    fun label(pkg: String?): String? = pkg?.let {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(it, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
    return buildList {
        label(e.dialer)?.let { add("電話：$it") }
        add("緊急通報（制限画面の「緊急通報」ボタン、ロック画面、電源メニュー・緊急SOS）")
        add("着信が鳴っている間と、アラームが鳴っている間（応答・停止できるように）")
        add("ロック画面・電源メニュー・音量の表示")
        add("Greatest Lock-in 自身（状態の確認のみ）")
        add("それ以外（時計・設定・メッセージ等）はロック中は使えません")
    }
}
