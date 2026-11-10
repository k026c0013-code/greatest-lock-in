# ARCHITECTURE — GLI アーキテクチャ

## 1. 方針

- 単一Gradleモジュール（`:app`）。責務はパッケージ境界で分離する。
- 依存方向：`presentation` → `domain` ← `data` / `system` / `enforcement`。domainはAndroid SDKに依存しない（`java.time` と Kotlin標準・coroutinesのみ）。
- DIは手書きの `AppContainer`（Applicationが保持）。Hilt等は導入しない（ADR-004）。
- 状態は「永続データ＋現在時刻」から毎回再計算する。メモリ上の状態はキャッシュに過ぎない。

## 2. パッケージ構成

```text
app/src/main/java/<applicationId>/
  GliApplication.kt            # AppContainer生成
  AppContainer.kt              # 手動DI
  presentation/
    home/ onboarding/ schedule/ lockscreen/ settings/ diagnostics/ history/
  domain/
    model/        LockSchedule, LockEvent, AppSettings, PermissionSnapshot, ...
    schedule/     ScheduleEvaluator（純粋関数）, ScheduleValidator, IntervalMerger
    state/        ScheduleState, EnforcementState, EnforcementMode, ProtectionStatus
    usecase/      SaveSchedule, Reconcile（ScheduleCoordinatorの中核）, ...
    repository/   ScheduleRepository, SettingsRepository, EventLogRepository（interface）
    port/         TimeSource（Clock+ZoneId）, AlarmPort, CapabilityPort（interface）
  data/
    room/         GliDatabase, ScheduleEntity/Dao, LockEventEntity/Dao, Converters, migrations
    datastore/    SettingsDataStore
    repository/   *RepositoryImpl
  enforcement/
    api/          RestrictionController, RestrictionCapabilities, RestrictionModeSelector
    standard/
      accessibility/  GliAccessibilityService, ForegroundTracker
      overlay/        LockOverlayController（TYPE_ACCESSIBILITY_OVERLAY）
      exempt/         ExemptPackageResolver（RoleManager / Intent解決）
    deviceowner/  DeviceOwnerRestrictionController（Phase 9まで「常に利用不可」を返すプレースホルダ）
  system/
    alarm/        AndroidAlarmScheduler, BoundaryAlarmReceiver
    boot/         SystemEventReceiver（BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED, exact alarm権限変更）
    permission/   PermissionInspector（canScheduleExactAlarms, Accessibility有効判定）
  util/
```

## 3. 主要コンポーネント

| コンポーネント | 層 | 責務 | 依存 |
|---|---|---|---|
| `ScheduleEvaluator` | domain | `(now: ZonedDateTime, schedules) → Evaluation(isLockRequired, currentIntervalEnd, nextBoundary)` | なし（純粋） |
| `ScheduleValidator` | domain | FR-001のバリデーション | なし |
| `ScheduleCoordinator` | domain/usecase | `reconcile(reason)`：読み込み→判定→状態更新→アラーム再登録→制限要求→イベント記録。`Mutex`で直列化、冪等 | Repository, Evaluator, AlarmPort, RestrictionController, TimeSource |
| `LockStateRepository` | data（メモリ） | `StateFlow<ProtectionStatus>` を公開。UI・Serviceが購読 | — |
| `AndroidAlarmScheduler` | system | 単一固定`PendingIntent`（requestCode固定、`FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`）で `setExactAndAllowWhileIdle(RTC_WAKEUP)`。権限なし時は登録せず結果を返す。`SecurityException`を結果型へ | AlarmManager |
| `BoundaryAlarmReceiver` / `SystemEventReceiver` | system | `goAsync()`＋アプリスコープのCoroutineで `reconcile(reason)` を呼ぶだけ。タイムアウト約9秒 | Coordinator |
| `GliAccessibilityService` | enforcement | `TYPE_WINDOW_STATE_CHANGED` の `packageName` だけを受け取り `ForegroundTracker` に渡す。接続/切断を `CapabilityPort` に通知 | Tracker, OverlayController |
| `ForegroundTracker` | enforcement | 最後に前面化したパッケージ（メモリのみ）、中立パッケージ（IME・GLI自身）の除外、境界超過の遅延チェック | ExemptResolver |
| `LockOverlayController` | enforcement | オーバーレイの表示/非表示。**0枚か1枚**を保証（表示中なら内容更新のみ） | WindowManager（Service context） |
| `ExemptPackageResolver` | enforcement | 既定電話（`RoleManager.ROLE_DIALER`保持者）、時計（`AlarmClock.ACTION_SHOW_ALARMS`の解決先）、`com.android.systemui`等のシステムUI、有効なIME、GLI自身。結果はメモリキャッシュ、パッケージ変更時に再解決 | PackageManager, RoleManager, InputMethodManager |
| `StandardRestrictionController` | enforcement | `RestrictionController`実装。望ましい状態（ロック要求の有無）を保持し、Service接続時に適用 | Tracker, Overlay |
| `RestrictionModeSelector` | enforcement | MVPでは常に `STANDARD`（Accessibility無効なら `UNAVAILABLE`） | Capabilities |

### RestrictionController（案）

```kotlin
interface RestrictionController {
    val mode: EnforcementMode
    fun capabilities(): RestrictionCapabilities          // 権限・サービス・登録状態
    suspend fun setLockRequired(required: Boolean, until: Instant?): ApplyResult
    fun observeHealth(): StateFlow<EnforcementState>
}
```

AccessibilityServiceはOSがバインドするため、Controllerは「開始/停止」ではなく**望ましい状態の宣言**を受け、Serviceが接続されていればそれを反映する。Serviceが未接続なら `DEGRADED(ACCESSIBILITY_NOT_CONNECTED)` を返す。

## 4. データフロー

```text
[トリガー]                                     [reconcile(reason)]                         [出力]
App起動/Home表示 ─┐                          1. schedules, settings 読込
BOOT_COMPLETED ───┤                          2. now = TimeSource.now()
TIME_SET/TZ ──────┤                          3. eval = Evaluator(now, enabled schedules)
PACKAGE_REPLACED ─┼─► ScheduleCoordinator ─► 4. AlarmScheduler.scheduleNext(eval.nextBoundary) ─► AlarmManager
権限付与 ─────────┤     (Mutex, 冪等)        5. RestrictionController.setLockRequired(...)      ─► Overlay
境界アラーム ─────┤                          6. LockStateRepository.update(status)             ─► UI / Service
スケジュール保存 ─┤                          7. 変化があれば LockEvent 記録                    ─► Room
A11y接続/切断 ────┘
```

### 境界アラームの補完（ポーリングなしの自己修復）

- `ForegroundTracker` は最新の `Evaluation.nextBoundary` を保持する。前面化イベント受信時に `now >= nextBoundary` なら `reconcile(LATE_BOUNDARY)` を起動する。アラームが遅延・欠落しても、ユーザーが端末を操作した最初のイベントで状態が正される。
- Accessibility Service稼働中は `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` を動的登録し、画面点灯時にも同様にチェックする（これらはマニフェスト登録不可）。
- いずれもイベント駆動であり、定期ポーリングではない。

### ロック開始時に既にアプリを使っている場合

境界アラーム→`setLockRequired(true)` の時点で、`ForegroundTracker` の最後の前面パッケージが例外でなければ即座にオーバーレイを表示する。最後の前面パッケージが不明（Service再接続直後など）の場合も**安全側としてオーバーレイを表示**し、例外アプリの前面化イベントで外す。

## 5. データモデル

### Room（スケジュールとイベント）

`schedules`
| 列 | 型 | 備考 |
|---|---|---|
| id | INTEGER PK autoGenerate | |
| name | TEXT | |
| start_minute | INTEGER | 0..1439 |
| end_minute | INTEGER | 0..1439, ≠start |
| days_mask | INTEGER | bit0=月 … bit6=日（ISO順）。空集合不可 |
| enabled | INTEGER(bool) | 既定 false |
| created_at / updated_at | INTEGER | epoch millis（Instant） |

`lock_events`
| 列 | 型 | 備考 |
|---|---|---|
| id | INTEGER PK | |
| type | TEXT | `SCHEDULE_ENABLED`, `LOCK_STARTED`, `LOCK_ENDED`, `ALARM_SCHEDULED`, `ALARM_FAILED`, `PERMISSION_LOST`, `PERMISSION_RESTORED`, `A11Y_CONNECTED`, `A11Y_DISCONNECTED`, … |
| occurred_at | INTEGER | Instant |
| result | TEXT | `SUCCESS` / `FAILURE` / `PARTIAL` |
| error_code | TEXT? | 例 `EXACT_ALARM_DENIED`。例外メッセージやパッケージ名は入れない |
| trigger | TEXT? | reconcileの理由（`BOOT`, `ALARM`, `TIME_SET` …） |

保持期間：既定90日／最大5000件（Phase 2で確定）。ユーザーが全削除可能。

### DataStore（Preferences）

`onboarding_completed`, `selected_mode`（MVPは`STANDARD`固定）, `last_reconcile_at`, `last_known_schedule_state`, `last_diagnostics_at`, `last_permission_snapshot`（差分検出用）。

`PermissionSnapshot` は実行時に生成し、直前値との差分を `lock_events` に記録する。

## 6. スレッド・ライフサイクル

- Receiver：`goAsync()` → `AppContainer.appScope`（`SupervisorJob + Dispatchers.Default`）で処理し、finallyで`finish()`。
- DB I/Oは`Dispatchers.IO`。Accessibilityイベントのハンドラは同期・軽量（パッケージ名比較のみ）。オーバーレイ操作はメインスレッド。
- Context/System Serviceをグローバル変数に保持しない（`AppContainer`はApplication Contextのみ保持）。
- WorkManagerは時刻精度が必要な処理には使わない（MVPでは導入しない）。
