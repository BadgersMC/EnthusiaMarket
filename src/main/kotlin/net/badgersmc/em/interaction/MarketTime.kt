package net.badgersmc.em.interaction

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Display formatting for Market messages. Command input still uses ISO values. */
internal object MarketTime {
    private val deadlineFormat = DateTimeFormatter.ofPattern("MMM d, uuuu 'at' h:mm a 'UTC'", Locale.US)
        .withZone(ZoneOffset.UTC)

    fun dateTime(instant: Instant): String = when (instant) {
        Instant.MAX -> "after the first bid"
        else -> deadlineFormat.format(instant)
    }

    fun duration(duration: Duration): String {
        val value = duration.coerceAtLeast(Duration.ZERO)
        return listOf(
            value.toDays() to "day",
            value.toHoursPart().toLong() to "hour",
            value.toMinutesPart().toLong() to "minute",
            value.toSecondsPart().toLong() to "second",
        ).filter { (count, _) -> count > 0L }
            .joinToString(", ") { (count, unit) -> if (count == 1L) "$count $unit" else "$count ${unit}s" }
            .ifEmpty { "0 seconds" }
    }
}
