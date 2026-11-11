package io.github.k026c0013code.gli.enforcement.standard

/**
 * The single rule deciding whether the restriction overlay is shown. Pure; unit-tested.
 *
 * Safety conditions win over restriction (fail open): the overlay is never shown over the keyguard (emergency
 * calls), while a call rings / is active or an alarm sounds, or while a System UI surface was just shown.
 */
object CoverPolicy {

    data class Input(
        val lockRequired: Boolean,
        val keyguardLocked: Boolean,
        val safetyCritical: Boolean,
        val suspendedForSystemUi: Boolean,
        /** Last foreground package; null when unknown (e.g. right after the service connected). */
        val foreground: String?,
        val allowed: Set<String>,
    )

    fun shouldCover(i: Input): Boolean {
        if (!i.lockRequired) return false
        if (i.keyguardLocked || i.safetyCritical || i.suspendedForSystemUi) return false
        // Unknown foreground while locked: cover (safe default; an exempt app's next event removes it).
        return i.foreground == null || i.foreground !in i.allowed
    }
}
