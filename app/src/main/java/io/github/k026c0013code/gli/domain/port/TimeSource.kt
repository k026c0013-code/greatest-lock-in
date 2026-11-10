package io.github.k026c0013code.gli.domain.port

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Injectable "now" so schedule logic is testable (ADR-009). */
interface TimeSource {
    fun now(): Instant
    fun zone(): ZoneId
    fun zonedNow(): ZonedDateTime = ZonedDateTime.ofInstant(now(), zone())
}

/** Production implementation: system clock, *current* default zone (re-read every call so TZ changes apply). */
object SystemTimeSource : TimeSource {
    override fun now(): Instant = Clock.systemUTC().instant()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** Fixed time for tests and previews. */
class FixedTimeSource(private val instant: Instant, private val zoneId: ZoneId) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
}
