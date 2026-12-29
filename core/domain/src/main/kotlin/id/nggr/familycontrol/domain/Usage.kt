package id.nggr.familycontrol.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

data class AppUsage(val packageName: String, val displayName: String, val foreground: Duration)

/** Aggregated usage of one local calendar day. Totals are estimates based on OS events. */
data class UsageDay(val date: LocalDate, val apps: List<AppUsage>) {
    val total: Duration = apps.fold(Duration.ZERO) { sum, app -> sum + app.foreground }
}

/** A day in a report. [usage] is null when nothing was received: missing is not zero. */
data class ReportDay(val date: LocalDate, val usage: UsageDay?)

data class UsageReport(val days: List<ReportDay>) {
    val today: UsageDay? get() = days.lastOrNull()?.usage
    val hasAnyData: Boolean get() = days.any { it.usage != null }

    /** Average over days that have data, or null if there are none. */
    val dailyAverage: Duration?
        get() {
            val known = days.mapNotNull { it.usage }
            if (known.isEmpty()) return null
            return known.fold(Duration.ZERO) { sum, day -> sum + day.total }
                .dividedBy(known.size.toLong())
        }

    /** Per-app totals over the whole period, longest first. */
    val byApp: List<AppUsage>
        get() = days.mapNotNull { it.usage }
            .flatMap { it.apps }
            .groupBy { it.packageName }
            .map { (packageName, rows) ->
                AppUsage(
                    packageName = packageName,
                    displayName = rows.last().displayName,
                    foreground = rows.fold(Duration.ZERO) { sum, row -> sum + row.foreground },
                )
            }
            .sortedWith(compareByDescending<AppUsage> { it.foreground }.thenBy { it.packageName })

    companion object {
        const val PERIOD_DAYS = 7

        /** Builds a 7-day window ending [today]. Repeated uploads of a date keep the last one. */
        fun lastSevenDays(today: LocalDate, received: List<UsageDay>): UsageReport {
            val byDate = received.associateBy { it.date }
            return UsageReport(
                (PERIOD_DAYS - 1 downTo 0).map { offset ->
                    val date = today.minusDays(offset.toLong())
                    ReportDay(date, byDate[date])
                },
            )
        }
    }
}

/**
 * How recent the last sync is. There is deliberately no "offline" value: a late background sync
 * does not prove that a phone is disconnected.
 */
enum class Freshness {
    RECENT, DELAYED, UNKNOWN;

    companion object {
        /** Sync is requested every 30 minutes; two missed runs count as delayed. */
        val RECENT_LIMIT: Duration = Duration.ofMinutes(90)

        fun of(lastSync: Instant?, now: Instant): Freshness = when {
            lastSync == null || lastSync.isAfter(now) -> UNKNOWN
            Duration.between(lastSync, now) <= RECENT_LIMIT -> RECENT
            else -> DELAYED
        }
    }
}
