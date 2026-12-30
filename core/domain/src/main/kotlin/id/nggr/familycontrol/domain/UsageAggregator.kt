package id.nggr.familycontrol.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The part of Android's usage events that is needed to measure time in the foreground. */
data class UsageEvent(
    val at: Instant,
    val type: Type,
    val packageName: String = "",
    val activity: String = "",
) {
    enum class Type { RESUMED, PAUSED, SCREEN_OFF, SHUTDOWN, STARTUP }
}

/**
 * Turns events into foreground time per local calendar day and package.
 *
 * Android's own daily totals follow its internal intervals instead of midnight, so the time is
 * added up here from single events.
 */
object UsageAggregator {
    fun perDay(
        events: List<UsageEvent>,
        from: Instant,
        now: Instant,
        zone: ZoneId,
    ): Map<LocalDate, Map<String, Duration>> {
        val totals = sortedMapOf<LocalDate, MutableMap<String, Duration>>()
        val open = mutableMapOf<String, Foreground>()

        fun close(packageName: String, at: Instant) {
            val since = open.remove(packageName)?.since ?: return
            var start = maxOf(since, from)
            val end = minOf(at, now)
            while (start < end) {
                val date = start.atZone(zone).toLocalDate()
                val stop = minOf(end, date.plusDays(1).atStartOfDay(zone).toInstant())
                totals.getOrPut(date, ::mutableMapOf)
                    .merge(packageName, Duration.between(start, stop), Duration::plus)
                start = stop
            }
        }

        fun closeAll(at: Instant) = open.keys.toList().forEach { close(it, at) }

        var previous = from
        for (event in events.sortedBy { it.at }) {
            when (event.type) {
                UsageEvent.Type.RESUMED ->
                    open.getOrPut(event.packageName) { Foreground(event.at) }.activities += event.activity
                // An app that moves between its own screens stays in the foreground.
                UsageEvent.Type.PAUSED -> open[event.packageName]?.let {
                    it.activities -= event.activity
                    if (it.activities.isEmpty()) close(event.packageName, event.at)
                }
                UsageEvent.Type.SCREEN_OFF, UsageEvent.Type.SHUTDOWN -> closeAll(event.at)
                // After an empty battery there is no end event. Time without power is not usage.
                UsageEvent.Type.STARTUP -> closeAll(previous)
            }
            previous = event.at
        }
        closeAll(now)
        return totals
    }

    private class Foreground(val since: Instant) {
        val activities = mutableSetOf<String>()
    }
}
