package id.nggr.familycontrol.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAndPolicyTest {
    private val today = LocalDate.of(2026, 12, 29)

    private fun day(date: LocalDate, vararg minutes: Pair<String, Long>) = UsageDay(
        date,
        minutes.map { (name, value) -> AppUsage("demo.$name", name, Duration.ofMinutes(value)) },
    )

    @Test
    fun `missing days stay missing and do not lower the average`() {
        val report = UsageReport.lastSevenDays(
            today,
            listOf(day(today, "a" to 60), day(today.minusDays(3), "a" to 120)),
        )
        assertEquals(7, report.days.size)
        assertEquals(2, report.days.count { it.usage != null })
        assertEquals(Duration.ofMinutes(90), report.dailyAverage)
    }

    @Test
    fun `duplicate upload replaces instead of adding`() {
        val report = UsageReport.lastSevenDays(
            today,
            listOf(day(today, "a" to 60), day(today, "a" to 75)),
        )
        assertEquals(Duration.ofMinutes(75), report.today?.total)
    }

    @Test
    fun `days outside the window are ignored`() {
        val old = day(today.minusDays(7), "a" to 60)
        val future = day(today.plusDays(1), "a" to 60)
        val report = UsageReport.lastSevenDays(today, listOf(old, future))
        assertFalse(report.hasAnyData)
        assertNull(report.dailyAverage)
        assertNull(report.today)
    }

    @Test
    fun `apps are summed over days and sorted`() {
        val report = UsageReport.lastSevenDays(
            today,
            listOf(
                day(today, "a" to 10, "b" to 30),
                day(today.minusDays(1), "a" to 45),
            ),
        )
        assertEquals(listOf("a", "b"), report.byApp.map { it.displayName })
        assertEquals(Duration.ofMinutes(55), report.byApp.first().foreground)
    }

    @Test
    fun `freshness never claims offline`() {
        val now = Instant.parse("2026-12-29T07:00:00Z")
        assertEquals(Freshness.UNKNOWN, Freshness.of(null, now))
        assertEquals(Freshness.UNKNOWN, Freshness.of(now.plusSeconds(60), now))
        assertEquals(Freshness.RECENT, Freshness.of(now.minus(Freshness.RECENT_LIMIT), now))
        assertEquals(
            Freshness.DELAYED,
            Freshness.of(now.minus(Freshness.RECENT_LIMIT).minusSeconds(1), now),
        )
    }

    @Test
    fun `bedtime across midnight`() {
        val window = BedtimeWindow(LocalTime.of(21, 0), LocalTime.of(5, 30))
        assertTrue(LocalTime.of(21, 0) in window)
        assertTrue(LocalTime.MIDNIGHT in window)
        assertFalse(LocalTime.of(5, 30) in window)
        assertFalse(LocalTime.NOON in window)
    }

    @Test
    fun `bedtime within one day`() {
        val window = BedtimeWindow(LocalTime.of(13, 0), LocalTime.of(15, 0))
        assertTrue(LocalTime.of(14, 0) in window)
        assertFalse(LocalTime.of(22, 0) in window)
    }

    @Test
    fun `policy evaluation`() {
        val policy = FamilyPolicy(1, Duration.ofMinutes(120), null)
        val noon = LocalTime.NOON
        assertEquals(
            Duration.ofMinutes(30),
            policy.evaluate(Duration.ofMinutes(90), noon).remaining,
        )
        assertTrue(policy.evaluate(Duration.ofMinutes(150), noon).limitReached)
        // Unknown usage must not be reported as "limit not reached, everything left".
        assertNull(policy.evaluate(null, noon).remaining)
        assertFalse(policy.evaluate(null, noon).limitReached)
    }

    @Test
    fun `invalid policies are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            FamilyPolicy(1, Duration.ofMinutes(5), null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BedtimeWindow(LocalTime.NOON, LocalTime.NOON)
        }
    }
}
