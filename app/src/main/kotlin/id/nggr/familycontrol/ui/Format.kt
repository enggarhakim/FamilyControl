package id.nggr.familycontrol.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import id.nggr.familycontrol.R
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Indonesian: Locale = Locale.forLanguageTag("id-ID")
private val TimeFormat = DateTimeFormatter.ofPattern("HH.mm", Indonesian)
private val DateTimeFormat = DateTimeFormatter.ofPattern("d MMM, HH.mm", Indonesian)
val DayShortFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Indonesian)
val DayLongFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Indonesian)

fun LocalTime.label(): String = format(TimeFormat)

fun Instant.timeLabel(clock: Clock): String = atZone(clock.zone).format(TimeFormat)

fun Instant.dateTimeLabel(clock: Clock): String = atZone(clock.zone).format(DateTimeFormat)

@Composable
fun Duration.label(): String {
    val hours = toHours().toInt()
    val minutes = (toMinutes() % 60).toInt()
    return when {
        hours == 0 -> stringResource(R.string.duration_minutes, minutes)
        minutes == 0 -> stringResource(R.string.duration_hours, hours)
        else -> stringResource(R.string.duration_both, hours, minutes)
    }
}

@Composable
fun relativeTime(at: Instant?, clock: Clock): String {
    if (at == null) return stringResource(R.string.unknown)
    val minutes = Duration.between(at, clock.instant()).toMinutes()
    return when {
        minutes < 1 -> stringResource(R.string.time_now)
        minutes < 60 -> stringResource(R.string.time_minutes, minutes.toInt())
        minutes < 24 * 60 -> stringResource(R.string.time_hours, (minutes / 60).toInt())
        else -> at.dateTimeLabel(clock)
    }
}
