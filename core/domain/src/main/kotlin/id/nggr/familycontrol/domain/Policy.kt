package id.nggr.familycontrol.domain

import java.time.Duration
import java.time.LocalTime

/** May cross midnight, e.g. 21:00 to 05:30. Start is inclusive, end is exclusive. */
data class BedtimeWindow(val start: LocalTime, val end: LocalTime) {
    init {
        require(start != end) { "Bedtime start and end must differ" }
    }

    operator fun contains(time: LocalTime): Boolean =
        if (start < end) time >= start && time < end else time >= start || time < end
}

data class FamilyPolicy(val version: Int, val dailyLimit: Duration?, val bedtime: BedtimeWindow?) {
    init {
        require(version >= 0) { "Version must not be negative" }
        require(dailyLimit == null || dailyLimit in MIN_LIMIT..MAX_LIMIT) { "Limit out of range" }
    }

    companion object {
        val MIN_LIMIT: Duration = Duration.ofMinutes(30)
        val MAX_LIMIT: Duration = Duration.ofHours(12)
        val LIMIT_STEP: Duration = Duration.ofMinutes(15)
    }
}

/** What this phone can really do with a rule. An ordinary install is always [UNMANAGED]. */
enum class ManagementCapability { UNMANAGED, MANAGED_SUPPORTED, MANAGED_UNSUPPORTED }

data class PolicyStatus(val remaining: Duration?, val limitReached: Boolean, val isBedtime: Boolean)

/** Advisory only: this describes the rules and never blocks anything. */
fun FamilyPolicy.evaluate(usedToday: Duration?, now: LocalTime): PolicyStatus {
    val limit = dailyLimit
    val remaining =
        if (limit == null || usedToday == null) null else maxOf(Duration.ZERO, limit - usedToday)
    return PolicyStatus(
        remaining = remaining,
        limitReached = remaining == Duration.ZERO,
        isBedtime = bedtime?.contains(now) ?: false,
    )
}
