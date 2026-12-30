package id.nggr.familycontrol

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.core.content.edit
import id.nggr.familycontrol.domain.AppUsage
import id.nggr.familycontrol.domain.UsageAggregator
import id.nggr.familycontrol.domain.UsageDay
import id.nggr.familycontrol.domain.UsageEvent
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

/** Reads which apps were in the foreground and for how long. Nothing about their content. */
class UsageReader(private val context: Context) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)
    private val packages = context.packageManager

    fun isAllowed(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION") // Its replacement needs a newer Android version.
            ops.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(op, Process.myUid(), context.packageName)
        }
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT ->
                context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                    PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    /**
     * One entry per day from [first] until today, counting nothing before [since]. A past day
     * without any usage is left out: Android may simply have forgotten its events.
     */
    fun days(first: LocalDate, since: Instant, now: Instant): List<UsageDay> {
        val zone = ZoneId.systemDefault()
        val today = now.atZone(zone).toLocalDate()
        val from = maxOf(since, first.atStartOfDay(zone).toInstant())
        val perDay = UsageAggregator.perDay(events(from, now), from, now, zone)
        val names = appNames()
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.mapNotNull { date ->
            val apps = perDay[date].orEmpty()
                .filter { (name, time) -> name in names && time >= Duration.ofSeconds(1) }
                .map { (name, time) -> AppUsage(name, names.getValue(name), time) }
                .sortedByDescending { it.foreground }
                .take(MAX_APPS)
            UsageDay(date, apps).takeIf { apps.isNotEmpty() || date == today }
        }.toList()
    }

    /**
     * Today's usage for this phone's own screen, or null without permission. Android sends no
     * signal when the permission changes, so it is checked often while the screen is open.
     */
    fun today(since: (Instant) -> Instant): Flow<UsageDay?> = flow {
        var checks = 0
        var allowedBefore: Boolean? = null
        while (true) {
            val allowed = isAllowed()
            if (allowed != allowedBefore || checks % CHECKS_PER_READING == 0) {
                val now = Instant.now()
                val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
                emit(if (allowed) days(today, since(now), now).last() else null)
            }
            allowedBefore = allowed
            checks++
            delay(CHECK_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    private fun events(from: Instant, now: Instant): List<UsageEvent> {
        // An app may have been opened before the start.
        val begin = from.minus(Duration.ofHours(12)).toEpochMilli()
        val source = stats?.queryEvents(begin, now.toEpochMilli()) ?: return emptyList()
        val event = UsageEvents.Event()
        return buildList {
            while (source.getNextEvent(event)) {
                val type = when (event.eventType) {
                    // Same values as ACTIVITY_RESUMED and ACTIVITY_PAUSED since Android 10.
                    @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_FOREGROUND ->
                        UsageEvent.Type.RESUMED
                    @Suppress("DEPRECATION") UsageEvents.Event.MOVE_TO_BACKGROUND ->
                        UsageEvent.Type.PAUSED
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEvent.Type.SCREEN_OFF
                    UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEvent.Type.SHUTDOWN
                    UsageEvents.Event.DEVICE_STARTUP -> UsageEvent.Type.STARTUP
                    else -> continue
                }
                add(
                    UsageEvent(
                        Instant.ofEpochMilli(event.timeStamp),
                        type,
                        event.packageName.orEmpty(),
                        event.className.orEmpty(),
                    ),
                )
            }
        }
    }

    /** Apps a person can open, without home screens. System parts are of no use to a family. */
    private fun appNames(): Map<String, String> {
        fun handling(category: String) =
            packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
        val home = handling(Intent.CATEGORY_HOME).map { it.activityInfo.packageName }.toSet()
        return handling(Intent.CATEGORY_LAUNCHER)
            .map { it.activityInfo.applicationInfo }
            .filter { it.packageName !in home }
            .associate { it.packageName to packages.getApplicationLabel(it).toString() }
    }

    private companion object {
        /** The Worker refuses longer lists. */
        const val MAX_APPS = 100
        const val CHECK_INTERVAL_MS = 2_000L
        const val CHECKS_PER_READING = 30
    }
}

fun UsageDay.toJson(): JSONObject = JSONObject()
    .put("date", date.toString())
    .put(
        "apps",
        JSONArray(
            apps.map {
                JSONObject()
                    .put("packageName", it.packageName)
                    .put("name", it.displayName)
                    .put("foregroundMs", it.foreground.toMillis())
            },
        ),
    )

/** Since when this phone shares and up to which day it did. Holds no usage data. */
class SharingRecord(context: Context) {
    private val prefs = context.getSharedPreferences("sharing", Context.MODE_PRIVATE)

    /** The first call after pairing fixes the start. */
    @Synchronized
    fun since(deviceId: String, now: Instant): Instant {
        if (prefs.getString(DEVICE, null) != deviceId) {
            prefs.edit(commit = true) {
                clear()
                putString(DEVICE, deviceId)
                putLong(SINCE, now.toEpochMilli())
            }
        }
        return Instant.ofEpochMilli(prefs.getLong(SINCE, now.toEpochMilli()))
    }

    fun sentThrough(deviceId: String): LocalDate? =
        prefs.getString(SENT, null)?.takeIf { prefs.getString(DEVICE, null) == deviceId }
            ?.let(LocalDate::parse)

    @Synchronized
    fun markSent(deviceId: String, date: LocalDate) {
        if (prefs.getString(DEVICE, null) != deviceId) return
        prefs.edit(commit = true) { putString(SENT, date.toString()) }
    }

    @Synchronized
    fun clear() = prefs.edit(commit = true) { clear() }

    private companion object {
        const val DEVICE = "device"
        const val SINCE = "since"
        const val SENT = "sent_through"
    }
}
