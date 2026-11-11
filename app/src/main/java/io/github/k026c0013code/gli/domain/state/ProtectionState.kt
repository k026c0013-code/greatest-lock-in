package io.github.k026c0013code.gli.domain.state

/** Axis 1: is "now" inside a scheduled lock interval? (docs/STATE_MODEL.md) */
enum class ScheduleState { OUTSIDE_SCHEDULE, INSIDE_SCHEDULE }

/** Axis 3: which restriction mechanism is in use. */
enum class EnforcementMode { STANDARD, DEVICE_OWNER, UNAVAILABLE }

/** Axis 2: health of the restriction mechanism. Derived, never persisted. */
enum class EnforcementState { NOT_APPLICABLE, READY, APPLYING, ACTIVE, DEGRADED, FAILED }

/** Why protection is incomplete. Several can apply at once. */
enum class DegradationReason {
    EXACT_ALARM_DENIED,
    ALARM_FAILED,
    ACCESSIBILITY_DISABLED,
    ACCESSIBILITY_NOT_CONNECTED,
    OVERLAY_FAILED,
    /** "他のアプリの上に重ねて表示" not granted: the fallback overlay may cover the power menu / heads-ups. */
    OVERLAY_PERMISSION_DENIED,
    NO_ENABLED_SCHEDULE,
    ONBOARDING_INCOMPLETE,
    DEVICE_OWNER_NOT_PROVISIONED,
}
