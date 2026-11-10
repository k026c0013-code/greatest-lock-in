# STATE MODEL — 状態モデルと判定アルゴリズム

## 1. 3軸の状態（単一Booleanで表さない）

```kotlin
enum class ScheduleState { OUTSIDE_SCHEDULE, INSIDE_SCHEDULE }

enum class EnforcementMode { STANDARD, DEVICE_OWNER, UNAVAILABLE }

enum class EnforcementState { NOT_APPLICABLE, READY, APPLYING, ACTIVE, DEGRADED, FAILED }

enum class DegradationReason {
    EXACT_ALARM_DENIED,          // 次の境界が正確に実行されない
    ACCESSIBILITY_DISABLED,      // 設定でOFF
    ACCESSIBILITY_NOT_CONNECTED, // ONだがOSがバインドしていない/切断
    OVERLAY_FAILED,              // addViewが失敗
    NO_ENABLED_SCHEDULE,         // 有効なスケジュールがない（情報）
    ONBOARDING_INCOMPLETE,
}

data class ProtectionStatus(
    val schedule: ScheduleState,
    val mode: EnforcementMode,
    val enforcement: EnforcementState,
    val reasons: Set<DegradationReason>,
    val currentIntervalEnd: Instant?, // INSIDE時の解除予定
    val nextBoundary: Instant?,       // 次の状態変化
    val evaluatedAt: Instant,
)
```

## 2. 状態の導出規則

`EnforcementState` は「予定」と「能力・実適用」から**導出**する（保存しない）。

| ScheduleState | 能力（exact alarm / A11y有効 / A11y接続） | 実適用 | EnforcementState | UI表示 |
|---|---|---|---|---|
| OUTSIDE | すべて満たす | — | `READY` | 準備完了（次回開始 23:00） |
| OUTSIDE | いずれか不足 | — | `DEGRADED` | 準備不足（理由列挙） |
| OUTSIDE | 有効スケジュールなし | — | `NOT_APPLICABLE` | スケジュール未設定 |
| INSIDE | すべて満たす | 適用処理中 | `APPLYING` | 制限を開始しています |
| INSIDE | すべて満たす | 受理済み※ | `ACTIVE` | 制限中（通常保護・ベストエフォート） |
| INSIDE | A11y無効/未接続 | 不可 | `DEGRADED` | **制限できていません**（理由） |
| INSIDE | exact alarmなし、A11y OK | 受理済み | `DEGRADED` | 制限中だが解除・次回の時刻精度が保証されない |
| 任意 | 例外・内部不整合（例：INSIDEなのに有効スケジュールなし） | — | `FAILED` | 保護エラー（エラーコード） |

※「受理済み」＝Serviceが接続されており、`setLockRequired(true)` を反映した状態。オーバーレイは例外アプリ前面時には非表示なので、「オーバーレイが今見えていること」をACTIVEの条件にはしない。オーバーレイの`addView`が例外を投げた場合は `DEGRADED(OVERLAY_FAILED)`。

原典 FR-010 の6ラベル（OUTSIDE_SCHEDULE / INSIDE_SCHEDULE / ENFORCEMENT_READY / ENFORCEMENT_ACTIVE / DEGRADED / ERROR）は上表のUI表示に対応させる。

## 3. 遷移

```text
                 境界アラーム/再評価（start到達）
 OUTSIDE ───────────────────────────────────────► INSIDE
   ▲   READY|DEGRADED|NOT_APPLICABLE               APPLYING ─► ACTIVE
   │                                               │  ▲          │
   │                                               │  │A11y再接続 │A11y切断/無効化/権限喪失
   │                                               ▼  │          ▼
   │                                               DEGRADED ◄────┘
   │                 境界アラーム/再評価（end到達、他区間なし）
   └──────────────────────────────────────────── INSIDE（オーバーレイ撤去 → OUTSIDE）
```

- すべての遷移は `reconcile()` の結果として起こる。イベントの種類から直接状態を決めない。
- `reconcile()` は同じ入力に対して同じ出力を返す（冪等）。重複呼び出しで生じる差分はゼロ。
- `LockEvent` は**状態が変化したときのみ**記録（`LOCK_STARTED` / `LOCK_ENDED` / `PERMISSION_LOST` など）。

## 4. ScheduleEvaluator アルゴリズム

入力：`now: ZonedDateTime`（端末ゾーン）、`schedules: List<LockSchedule>`（有効なもののみ）
出力：`Evaluation(isLockRequired, currentIntervalEnd: ZonedDateTime?, nextBoundary: ZonedDateTime?)`

```text
H = 9（探索日数）
intervals = []
for s in schedules:
  for offset in -1 .. H:                      # 前日（日付またぎ分）から H 日先まで
    d = now.toLocalDate() + offset
    if d.dayOfWeek ∉ s.days: continue
    start = resolve(d, s.startMinute)
    end   = resolve(if s.start < s.end then d else d+1, s.endMinute)
    intervals += [start, end)
merged = mergeUnion(sortByStart(intervals))   # 重なり・接触（a.end == b.start）を結合
cur = merged.find { it.start <= now < it.end }
if cur != null:
  isLockRequired = true
  currentIntervalEnd = cur.end
  nextBoundary = cur.end   （cur.end が探索範囲末尾に達する場合は horizonEnd を「再評価時刻」として返す）
else:
  isLockRequired = false
  nextBoundary = merged.firstOrNull { it.start > now }?.start   （なければ null＝アラーム不要）

resolve(date, minute) = ZonedDateTime.of(date, LocalTime.of(minute / 60, minute % 60), zone)
  # DST：ギャップは後ろへずれ、重複は早いオフセット（java.time既定）
```

- 1区間は24時間未満（start≠end）なので、前日分（offset = -1）を見れば日付またぎは網羅できる。
- 複数スケジュールで区間が途切れなく続く場合、`nextBoundary` は探索範囲末尾（再評価用）とし、UIの解除予定は「9日以上先」と表示する。
- `nextBoundary` は「状態が変わる時刻」。AlarmManagerにはこれ1件だけを登録する。

## 5. 時刻変更・タイムゾーン

- `TIME_SET` / `TIMEZONE_CHANGED` → `reconcile(TIME_CHANGE)`：新しいローカル時刻で再判定しアラームを再登録。
- `RTC_WAKEUP` は壁時計基準。時刻を手動で動かして境界を飛び越えても、`TIME_SET` の再評価で状態は正される。
- 端末時刻を変えればロックを終わらせられる（既知の制約、[RISKS.md](RISKS.md) R-012）。

## 6. 起動シーケンス

1. `BOOT_COMPLETED`（ユーザーの初回ロック解除後）→ `reconcile(BOOT)`
2. アラーム再登録（再起動でアラームは全消去される：公式）
3. AccessibilityServiceはOSが再バインド → `onServiceConnected` → `reconcile(A11Y_CONNECTED)` → INSIDEならオーバーレイ適用
4. 1と3の順序は保証されないが、どちらも `reconcile` を呼ぶだけなので同じ結果に収束する
