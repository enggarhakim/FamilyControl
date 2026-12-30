package id.nggr.familycontrol.domain

import id.nggr.familycontrol.domain.UsageEvent.Type
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageAggregatorTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private val today = LocalDate.of(2026, 12, 29)

    private fun at(time: String, date: LocalDate = today): Instant =
        LocalDateTime.parse("${date}T$time").atZone(zone).toInstant()

    private fun event(time: String, type: Type, app: String = "", activity: String = "main") =
        UsageEvent(at(time), type, app, activity)

    private fun minutes(
        vararg events: UsageEvent,
        from: Instant = at("00:00"),
        now: Instant = at("20:00"),
    ): Map<String, Long> = UsageAggregator.perDay(events.toList(), from, now, zone)[today].orEmpty()
        .mapValues { it.value.toMinutes() }

    @Test
    fun addsUpSeveralVisits() = assertEquals(
        mapOf("game" to 15L, "video" to 30L),
        minutes(
            event("08:00", Type.RESUMED, "game"),
            event("08:10", Type.PAUSED, "game"),
            event("08:10", Type.RESUMED, "video"),
            event("08:40", Type.PAUSED, "video"),
            event("09:00", Type.RESUMED, "game"),
            event("09:05", Type.PAUSED, "game"),
        ),
    )

    @Test
    fun movingBetweenScreensOfOneAppCountsOnce() = assertEquals(
        mapOf("game" to 20L),
        minutes(
            event("08:00", Type.RESUMED, "game", "menu"),
            event("08:05", Type.RESUMED, "game", "level"),
            event("08:06", Type.PAUSED, "game", "menu"),
            event("08:20", Type.PAUSED, "game", "level"),
        ),
    )

    @Test
    fun anAppStillOpenCountsUntilNow() = assertEquals(
        mapOf("game" to 60L),
        minutes(event("19:00", Type.RESUMED, "game")),
    )

    @Test
    fun screenOffEndsUsageEvenWithoutPause() = assertEquals(
        mapOf("game" to 5L),
        minutes(
            event("08:00", Type.RESUMED, "game"),
            event("08:05", Type.SCREEN_OFF),
            event("12:00", Type.PAUSED, "game"),
        ),
    )

    @Test
    fun timeWithoutPowerIsNotUsage() = assertEquals(
        mapOf("game" to 3L, "video" to 0L),
        minutes(
            event("08:00", Type.RESUMED, "game"),
            event("08:03", Type.RESUMED, "video"),
            event("11:00", Type.STARTUP),
        ) + ("video" to 0L),
    )

    @Test
    fun midnightSplitsUsageIntoTwoDays() {
        val yesterday = today.minusDays(1)
        val days = UsageAggregator.perDay(
            listOf(
                UsageEvent(at("23:40", yesterday), Type.RESUMED, "game"),
                UsageEvent(at("00:10"), Type.PAUSED, "game"),
            ),
            at("00:00", yesterday),
            at("20:00"),
            zone,
        )
        assertEquals(Duration.ofMinutes(20), days.getValue(yesterday)["game"])
        assertEquals(Duration.ofMinutes(10), days.getValue(today)["game"])
    }

    @Test
    fun nothingBeforeTheStartIsCounted() = assertEquals(
        mapOf("game" to 10L),
        minutes(
            event("07:00", Type.RESUMED, "video"),
            event("07:30", Type.PAUSED, "video"),
            event("07:50", Type.RESUMED, "game"),
            event("08:10", Type.PAUSED, "game"),
            from = at("08:00"),
        ),
    )

    @Test
    fun aPauseWithoutStartIsIgnored() =
        assertEquals(emptyMap<String, Long>(), minutes(event("08:00", Type.PAUSED, "game")))
}
