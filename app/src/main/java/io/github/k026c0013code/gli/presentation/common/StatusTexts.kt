package io.github.k026c0013code.gli.presentation.common

import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementState

/** User-facing wording. Never claims protection that is not confirmed (B-3, H-3). */
object StatusTexts {

    fun enforcement(s: EnforcementState): String = when (s) {
        EnforcementState.NOT_APPLICABLE -> "スケジュール未設定"
        EnforcementState.READY -> "準備完了"
        EnforcementState.APPLYING -> "制限を開始しています"
        EnforcementState.ACTIVE -> "制限中（通常保護・ベストエフォート）"
        EnforcementState.DEGRADED -> "準備不足（制限が不完全です）"
        EnforcementState.FAILED -> "保護エラー"
    }

    fun reason(r: DegradationReason): String = when (r) {
        DegradationReason.EXACT_ALARM_DENIED -> "「アラームとリマインダー」が未許可のため、開始・終了の時刻が遅れることがあります"
        DegradationReason.ALARM_FAILED -> "次の切り替え時刻を登録できませんでした"
        DegradationReason.ACCESSIBILITY_DISABLED -> "アプリ制限機能（ユーザー補助）がオフです"
        DegradationReason.ACCESSIBILITY_NOT_CONNECTED -> "アプリ制限機能（ユーザー補助）が動いていません"
        DegradationReason.OVERLAY_FAILED -> "制限画面を表示できませんでした"
        DegradationReason.OVERLAY_PERMISSION_DENIED -> "「他のアプリの上に重ねて表示」が未許可です（電源メニュー等が制限画面に隠れるおそれ）"
        DegradationReason.NO_ENABLED_SCHEDULE -> "有効なスケジュールがありません"
        DegradationReason.ONBOARDING_INCOMPLETE -> "初回セットアップが完了していません"
        DegradationReason.DEVICE_OWNER_NOT_PROVISIONED -> "管理対象モードは設定されていません"
    }

    fun event(t: LockEventType): String = when (t) {
        LockEventType.SCHEDULE_CREATED -> "スケジュールを作成"
        LockEventType.SCHEDULE_UPDATED -> "スケジュールを変更"
        LockEventType.SCHEDULE_DELETED -> "スケジュールを削除"
        LockEventType.SCHEDULE_ENABLED -> "スケジュールを有効化"
        LockEventType.SCHEDULE_DISABLED -> "スケジュールを無効化"
        LockEventType.LOCK_STARTED -> "ロック時間開始"
        LockEventType.LOCK_ENDED -> "ロック時間終了"
        LockEventType.ALARM_SCHEDULED -> "切り替え時刻を登録"
        LockEventType.ALARM_FAILED -> "切り替え時刻の登録に失敗"
        LockEventType.PERMISSION_LOST -> "権限が取り消された"
        LockEventType.PERMISSION_RESTORED -> "権限が許可された"
        LockEventType.A11Y_CONNECTED -> "制限機能が接続"
        LockEventType.A11Y_DISCONNECTED -> "制限機能が切断"
        LockEventType.A11Y_RECOVERED -> "止まっていた制限機能を自動で再起動"
        LockEventType.A11Y_RECOVERY_FAILED -> "制限機能の自動再起動に失敗"
        LockEventType.RECOVERY -> "再起動・更新後の復旧"
        LockEventType.RECONCILE_FAILED -> "状態の再計算に失敗"
    }

    fun trigger(code: String?): String = when (code) {
        null -> ""
        "APP_OPEN" -> "アプリ表示"
        "BOOT" -> "端末起動"
        "ALARM" -> "予定時刻"
        "TIME_CHANGE" -> "時刻変更"
        "TIMEZONE_CHANGE" -> "タイムゾーン変更"
        "PACKAGE_REPLACED" -> "アプリ更新"
        "PERMISSION_CHANGE" -> "権限変更"
        "SCHEDULE_CHANGED" -> "スケジュール変更"
        "A11Y_CONNECTED", "A11Y_DISCONNECTED" -> "制限機能の状態変化"
        "LATE_BOUNDARY" -> "遅延検出"
        else -> code
    }
}
