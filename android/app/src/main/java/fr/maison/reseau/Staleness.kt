package fr.maison.reseau

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

private val STALE_AFTER: Duration = Duration.ofMinutes(5)

/** True when [checkedAt] is strictly more than 5 minutes before [now]. */
fun isStale(checkedAt: Instant, now: Instant): Boolean =
    Duration.between(checkedAt, now) > STALE_AFTER

/** Agent timestamps carry an offset ("+00:00"); null when unparseable. */
fun parseInstantOrNull(s: String): Instant? =
    try {
        OffsetDateTime.parse(s).toInstant()
    } catch (e: Exception) {
        null
    }

/** An unparseable timestamp is treated as stale: never shown as a fresh OK. */
fun isStaleTimestamp(checkedAt: String, now: Instant): Boolean =
    parseInstantOrNull(checkedAt)?.let { isStale(it, now) } ?: true
