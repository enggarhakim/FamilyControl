package id.nggr.familycontrol

import android.app.NotificationManager
import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import id.nggr.familycontrol.domain.AuditEvent
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.ChildOverview
import id.nggr.familycontrol.domain.ChildRepository
import id.nggr.familycontrol.domain.DeviceBinding
import id.nggr.familycontrol.domain.EnrollmentGateway
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.ManagementCapability
import id.nggr.familycontrol.domain.ResetGateway
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.SessionStore
import id.nggr.familycontrol.domain.UsageDay
import id.nggr.familycontrol.domain.UsageReport
import id.nggr.familycontrol.ui.FamilyGuardApp
import id.nggr.familycontrol.ui.FamilyGuardTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The child's home screen of the real environment, with a repository that needs no server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "in-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChildPermissionUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 29)
    private val usage = MutableStateFlow<Load<UsageReport>>(Load.PermissionMissing)
    private var syncs = 0
    private val monitored = mutableListOf<SessionState>()

    private val repository = object : ChildRepository {
        override fun overview(): Flow<Load<ChildOverview>> = usage.map {
            Load.Ready(ChildOverview("Ibu Sari", null, NoRules, ManagementCapability.UNMANAGED, it))
        }

        override fun auditEvents(): Flow<Load<List<AuditEvent>>> = flowOf(Load.Empty)

        override suspend fun syncNow(): Result<Unit> {
            syncs++
            return Result.success(Unit)
        }
    }
    private val services = object : BackendServices {
        override val isConfigured = true
        override val clock: Clock = Clock.fixed(Instant.parse("2026-12-29T07:00:00Z"), ZoneId.of("Asia/Jakarta"))
        override val enrollment: EnrollmentGateway get() = error("unused")
        override val resetGateway: ResetGateway get() = error("unused")

        override fun parent(session: SessionState) = null

        override fun child(session: SessionState) = repository
    }
    private val store = object : SessionStore {
        override val state: Flow<SessionState> =
            flowOf(SessionState.Active(Role.CHILD, DeviceBinding("f", "p", "Naya")))

        override suspend fun save(state: SessionState) = Unit
    }

    private fun awaitText(text: String) = rule.waitUntil("text: $text", 15_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun screenshot(name: String) {
        val dir = System.getProperty("screenshotDir").orEmpty()
        if (dir.isEmpty()) return
        rule.waitForIdle()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun open() {
        val monitor = object : Monitor {
            override fun onSession(session: SessionState) {
                monitored += session
            }
        }
        val environment = AppEnvironment("test", services, demo = null, monitor = monitor)
        val viewModel = AppViewModel(environment, store, SavedStateHandle())
        rule.setContent { FamilyGuardTheme { FamilyGuardApp(viewModel) } }
        awaitText("Izin akses penggunaan belum diberikan")
    }

    @Test
    fun missingPermissionLeadsToAndroidSettings() {
        open()
        screenshot("13-anak-minta-izin")
        rule.onNode(hasText("Buka pengaturan izin") and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
        val started = shadowOf(rule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, started.action)
    }

    @Test
    fun grantingUsageAccessSendsDataOnce() {
        open()
        assertEquals(0, syncs)
        usage.value = Load.Ready(UsageReport.lastSevenDays(today, listOf(UsageDay(today, emptyList()))))
        awaitText("Pemakaian hari ini")
        rule.waitForIdle()
        assertEquals(1, syncs)
        assertEquals(0, rule.onAllNodes(hasText("Buka pengaturan izin")).fetchSemanticsNodes().size)
    }

    @Test
    fun blockedNotificationsAreExplained() {
        shadowOf(rule.activity.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        open()
        awaitText("Tampilkan tanda pendampingan")
        screenshot("14-anak-minta-notifikasi")
        assertEquals(1, rule.onAllNodes(hasText("Izinkan notifikasi")).fetchSemanticsNodes().size)
        assertEquals(0, monitored.size)
    }

    @Test
    fun allowedNotificationsHideTheRequestAndShowTheSign() {
        open()
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasText("Izinkan notifikasi")).fetchSemanticsNodes().size)
        assertEquals(1, monitored.size)
    }
}
