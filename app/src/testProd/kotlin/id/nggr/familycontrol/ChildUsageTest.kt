package id.nggr.familycontrol

import android.app.AppOpsManager
import android.app.Application
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.os.Process
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import id.nggr.familycontrol.domain.AppUsage
import id.nggr.familycontrol.domain.DeviceBinding
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.UsageDay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36])
class ChildUsageTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 12, 29)
    private val yesterday = today.minusDays(1)
    private val now = at("20:00")
    private val longAgo = at("00:00", today.minusDays(20))

    private fun at(time: String, date: LocalDate = today): Instant =
        LocalDateTime.parse("${date}T$time").atZone(ZoneId.systemDefault()).toInstant()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build())
        allowUsage(AppOpsManager.MODE_ALLOWED)
        install("com.game", "Game Balok", Intent.CATEGORY_LAUNCHER)
        install("com.home", "Layar Utama", Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_HOME)
        install("com.hidden", "Layanan", null)
    }

    private fun allowUsage(mode: Int) = shadowOf(app.getSystemService(AppOpsManager::class.java))
        .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, mode)

    private fun install(name: String, label: String, vararg categories: String?) {
        val application = ApplicationInfo().apply {
            packageName = name
            nonLocalizedLabel = label
            flags = ApplicationInfo.FLAG_INSTALLED
        }
        val activity = ActivityInfo().apply {
            packageName = name
            this.name = "$name.Main"
            applicationInfo = application
            exported = true
        }
        for (category in categories.filterNotNull()) {
            @Suppress("DEPRECATION") // Enough here: only the launcher query is under test.
            shadowOf(app.packageManager).addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(category),
                ResolveInfo().apply { activityInfo = activity },
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun used(name: String, start: Instant, end: Instant) {
        val stats = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        stats.addEvent(name, start.toEpochMilli(), UsageEvents.Event.ACTIVITY_RESUMED)
        stats.addEvent(name, end.toEpochMilli(), UsageEvents.Event.ACTIVITY_PAUSED)
    }

    private fun game(minutes: Long) =
        AppUsage("com.game", "Game Balok", Duration.ofMinutes(minutes))

    @Test
    fun readsOnlyAppsThatCanBeOpened() {
        used("com.game", at("08:00"), at("08:25"))
        used("com.home", at("08:25"), at("08:30"))
        used("com.hidden", at("08:30"), at("08:40"))
        assertEquals(
            listOf(UsageDay(today, listOf(game(25)))),
            UsageReader(app).days(today, longAgo, now),
        )
    }

    @Test
    fun aPastDayWithoutEventsIsMissingInsteadOfZero() {
        used("com.game", at("08:00", yesterday), at("08:10", yesterday))
        assertEquals(
            listOf(UsageDay(yesterday, listOf(game(10))), UsageDay(today, emptyList())),
            UsageReader(app).days(today.minusDays(3), longAgo, now),
        )
    }

    @Test
    fun usageFromBeforePairingIsNeverRead() {
        used("com.game", at("08:00"), at("09:00"))
        used("com.game", at("12:50"), at("13:05"))
        assertEquals(
            listOf(UsageDay(today, listOf(game(5)))),
            UsageReader(app).days(yesterday, at("13:00"), now).filter { it.apps.isNotEmpty() },
        )
    }

    @Test
    fun permissionFollowsAndroid() {
        val reader = UsageReader(app)
        assertTrue(reader.isAllowed())
        allowUsage(AppOpsManager.MODE_IGNORED)
        assertFalse(reader.isAllowed())
        allowUsage(AppOpsManager.MODE_DEFAULT)
        assertFalse(reader.isAllowed())
    }

    @Test
    fun sharingStartsAtPairingAndRestartsForANewPairing() {
        val record = SharingRecord(app)
        assertEquals(at("08:00"), record.since("a", at("08:00")))
        record.markSent("a", yesterday)
        assertEquals(at("08:00"), SharingRecord(app).since("a", now))
        assertEquals(yesterday, record.sentThrough("a"))
        assertEquals(now, record.since("b", now))
        assertNull(record.sentThrough("b"))
        record.markSent("a", today)
        assertNull(record.sentThrough("b"))
    }

    @Test
    fun uploadMatchesWhatTheGuardianReads() {
        val json = UsageDay(today, listOf(game(5))).toJson()
        val entry = json.getJSONArray("apps").getJSONObject(0)
        assertEquals(setOf("date", "apps"), json.keys().asSequence().toSet())
        assertEquals(setOf("packageName", "name", "foregroundMs"), entry.keys().asSequence().toSet())
        val stored = listOf(entry.keys().asSequence().associateWith { entry.get(it) })
        assertEquals(UsageDay(today, listOf(game(5))), parseUsageDay(json.getString("date"), stored))
        assertNull(parseUsageDay("2026-12-29", listOf(mapOf("name" to "x"))))
        assertNull(parseUsageDay(null, emptyList<Any>()))
    }

    @Test
    fun guardianSeesWhyDataIsMissing() {
        val day = UsageDay(today, listOf(game(5)))
        assertEquals(Load.PermissionMissing, usageLoad(false, today, Load.Ready(listOf(day))))
        assertEquals(Load.Empty, usageLoad(true, today, Load.Ready(emptyList())))
        assertEquals(Load.Loading, usageLoad(null, today, Load.Loading))
        val ready = usageLoad(true, today, Load.Ready(listOf(day))) as Load.Ready
        assertEquals(day, ready.value.today)
        assertEquals(1, ready.value.days.count { it.usage != null })
    }

    private fun active(role: Role) = SessionState.Active(role, DeviceBinding("f", "p", "Naya"))

    private fun isSyncing() = WorkManager.getInstance(app)
        .getWorkInfosForUniqueWork(ChildMonitor.WORK).get()
        .any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }

    private fun notifications() =
        shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    @Test
    fun onlyALinkedChildPhoneSyncsAndSaysSo() {
        shadowOf(app).grantPermissions("android.permission.POST_NOTIFICATIONS")
        val monitor = ChildMonitor(app)
        monitor.onSession(active(Role.PARENT))
        monitor.onSession(SessionState.Enrolling(Role.CHILD))
        assertFalse(isSyncing())
        assertTrue(notifications().isEmpty())

        monitor.onSession(active(Role.CHILD))
        monitor.onSession(active(Role.CHILD))
        assertTrue(isSyncing())
        val shown = notifications().single()
        assertTrue(shown.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)

        monitor.onSession(SessionState.ChoosingRole)
        assertFalse(isSyncing())
        assertTrue(notifications().isEmpty())
    }

    @Test
    fun aLeftoverRunOnAnUnlinkedPhoneStopsItself() = runBlocking {
        val worker = TestListenableWorkerBuilder<SyncWorker>(app).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertTrue(notifications().isEmpty())
    }

    @Test
    fun onlyARefusalEndsAccess() {
        assertTrue(ApiException("FORBIDDEN").endsAccess())
        assertFalse(ApiException("HTTP_502").endsAccess())
        assertFalse(java.io.IOException("No answer").endsAccess())
    }
}
