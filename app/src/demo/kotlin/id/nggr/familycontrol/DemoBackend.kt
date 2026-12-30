package id.nggr.familycontrol

import id.nggr.familycontrol.domain.AppUsage
import id.nggr.familycontrol.domain.AuditEvent
import id.nggr.familycontrol.domain.AuditType
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.BedtimeWindow
import id.nggr.familycontrol.domain.ChildOverview
import id.nggr.familycontrol.domain.ChildRepository
import id.nggr.familycontrol.domain.DeviceBinding
import id.nggr.familycontrol.domain.DeviceOverview
import id.nggr.familycontrol.domain.DeviceStatus
import id.nggr.familycontrol.domain.EnrollmentGateway
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Invitation
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.InvitationLedger
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.ManagementCapability
import id.nggr.familycontrol.domain.ParentRepository
import id.nggr.familycontrol.domain.ResetGateway
import id.nggr.familycontrol.domain.RevokeResult
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.UnlinkCode
import id.nggr.familycontrol.domain.UsageDay
import id.nggr.familycontrol.domain.UsageReport
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Synthetic, deterministic data. The clock is fixed so screens and tests never drift. */
private object Fixtures {
    val clock: Clock =
        Clock.fixed(Instant.parse("2026-12-29T07:05:00Z"), ZoneId.of("Asia/Jakarta"))
    private val today: LocalDate = LocalDate.now(clock)

    const val GUARDIAN = "Ibu Demo"
    const val NAYA = "demo-device-naya"
    const val RAKA = "demo-device-raka"

    val policy = FamilyPolicy(
        version = 1,
        dailyLimit = Duration.ofHours(2),
        bedtime = BedtimeWindow(LocalTime.of(21, 0), LocalTime.of(5, 30)),
    )

    /** Minutes per app, oldest day first. Null is a day without any upload. */
    private val minutes = listOf(
        listOf(40, 35, 20, 10),
        listOf(55, 20, 25, 0),
        null,
        listOf(35, 50, 30, 15),
        listOf(20, 75, 45, 0),
        listOf(45, 60, 35, 10),
        listOf(40, 25, 15, 10),
    )
    private val apps = listOf("belajar", "game", "video", "baca")
        .zip(listOf("Belajar Berhitung", "Game Balok", "Video Anak", "Buku Cerita"))

    val usage = UsageReport.lastSevenDays(
        today,
        minutes.mapIndexedNotNull { index, day ->
            day?.let {
                UsageDay(
                    today.minusDays(6L - index),
                    apps.zip(it).filter { (_, value) -> value > 0 }.map { (app, value) ->
                        AppUsage("demo.${app.first}", app.second, Duration.ofMinutes(value.toLong()))
                    },
                )
            }
        },
    )

    fun ago(minutes: Long): Instant = clock.instant().minus(Duration.ofMinutes(minutes))

    val audit = listOf(
        AuditEvent("1", AuditType.POLICY_CHANGED, GUARDIAN, ago(180)),
        AuditEvent("2", AuditType.SHARING_DECLINED, "Naya", ago(1_500)),
        AuditEvent("3", AuditType.SHARING_REQUESTED, GUARDIAN, ago(1_501)),
        AuditEvent("4", AuditType.DEVICE_PAIRED, GUARDIAN, ago(8_700)),
    )
}

class DemoBackend : BackendServices, DemoControls, EnrollmentGateway, ResetGateway {
    override val isConfigured = true
    override val clock: Clock = Fixtures.clock
    override val enrollment: EnrollmentGateway = this
    override val resetGateway: ResetGateway = this

    override val invitationCode = "482913"
    override val approvalCode = "246810"
    private val expiredCode = "111111"

    private val _scenario = MutableStateFlow(DemoScenario.NORMAL)
    override val scenario = _scenario.asStateFlow()

    private val policies = MutableStateFlow(
        mapOf(Fixtures.NAYA to Fixtures.policy, Fixtures.RAKA to FamilyPolicy(0, null, null)),
    )
    private val childSync = MutableStateFlow(Fixtures.ago(12))
    private val revoked = MutableStateFlow(emptySet<String>())
    private val ledger = InvitationLedger(Clock.systemUTC())

    init {
        issueDemoCodes()
    }

    private fun issueDemoCodes() {
        ledger.issue(invitationCode, Fixtures.GUARDIAN, Duration.ofDays(365))
        ledger.issue(expiredCode, Fixtures.GUARDIAN, Duration.ZERO)
    }

    override fun select(scenario: DemoScenario) {
        _scenario.value = scenario
    }

    override suspend fun signInGuardian() = Result.success(enrolled(Role.PARENT, Fixtures.GUARDIAN))

    override suspend fun inspectInvitation(code: String) = ledger.check(code)

    override suspend fun acceptInvitation(code: String): Result<SessionEvent.Enrolled> =
        if (ledger.redeem(code) is InvitationCheck.Valid) {
            Result.success(enrolled(Role.CHILD, "Naya"))
        } else {
            Result.failure(IllegalStateException("Invitation rejected"))
        }

    private fun enrolled(role: Role, name: String) = SessionEvent.Enrolled(
        role,
        DeviceBinding("demo-family", "demo-${role.name.lowercase()}", name),
    )

    override suspend fun revoke(session: SessionState.Active, approvalCode: String) = when {
        scenario.value == DemoScenario.OFFLINE -> RevokeResult.FAILED
        session.role == Role.CHILD && approvalCode != this.approvalCode ->
            RevokeResult.NOT_AUTHORIZED
        else -> RevokeResult.REVOKED
    }

    override suspend fun clearRoleData(session: SessionState.Active): Result<Unit> {
        policies.value = mapOf(
            Fixtures.NAYA to Fixtures.policy,
            Fixtures.RAKA to FamilyPolicy(0, null, null),
        )
        childSync.value = Fixtures.ago(12)
        revoked.value = emptySet()
        issueDemoCodes()
        return Result.success(Unit)
    }

    private fun <T> offline(): Result<T> = Result.failure(IllegalStateException("Demo offline"))

    override fun parent(session: SessionState): ParentRepository? =
        DemoParent().takeIf { (session as? SessionState.Active)?.role == Role.PARENT }

    override fun child(session: SessionState): ChildRepository? =
        DemoChild().takeIf { (session as? SessionState.Active)?.role == Role.CHILD }

    private fun <T> T.under(scenario: DemoScenario): Load<T> = when (scenario) {
        DemoScenario.NORMAL, DemoScenario.PERMISSION_MISSING -> Load.Ready(this)
        DemoScenario.LOADING -> Load.Loading
        DemoScenario.EMPTY -> Load.Empty
        DemoScenario.OFFLINE -> Load.Offline(this)
        DemoScenario.FAILED -> Load.Failed
    }

    private fun usageUnder(scenario: DemoScenario): Load<UsageReport> =
        if (scenario == DemoScenario.PERMISSION_MISSING) {
            Load.PermissionMissing
        } else {
            Load.Ready(Fixtures.usage)
        }

    private inner class DemoParent : ParentRepository {
        override fun devices() = combine(scenario, revoked) { scenario, revoked ->
            listOf(
                DeviceOverview(
                    DeviceStatus(Fixtures.NAYA, "Naya", "Android 15", 68, Fixtures.ago(12)),
                    usageUnder(scenario),
                ),
                // Second child: permission not granted and a late sync.
                DeviceOverview(
                    DeviceStatus(Fixtures.RAKA, "Raka", "Android 13", null, Fixtures.ago(320)),
                    Load.PermissionMissing,
                ),
            ).filterNot { it.status.id in revoked }.under(scenario)
        }

        override fun policy(deviceId: String): Flow<FamilyPolicy> =
            policies.map { it.getValue(deviceId) }

        override suspend fun savePolicy(deviceId: String, policy: FamilyPolicy): Result<Unit> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            if (deviceId !in policies.value) {
                return Result.failure(IllegalArgumentException("Unknown device"))
            }
            policies.update { it + (deviceId to policy) }
            return Result.success(Unit)
        }

        override fun auditEvents() = scenario.map { Fixtures.audit.under(it) }

        override suspend fun createInvitation(): Result<Invitation> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            issueDemoCodes()
            return Result.success(
                Invitation(
                    invitationCode,
                    Fixtures.GUARDIAN,
                    clock.instant() + Duration.ofMinutes(10),
                ),
            )
        }

        override suspend fun createUnlinkCode(deviceId: String): Result<UnlinkCode> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            val expiresAt = clock.instant() + Duration.ofMinutes(10)
            return Result.success(UnlinkCode(deviceId, approvalCode, expiresAt))
        }

        override suspend fun revokeDevice(deviceId: String): Result<Unit> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            revoked.update { it + deviceId }
            return Result.success(Unit)
        }

        override suspend fun deleteFamily(): Result<Unit> =
            if (scenario.value == DemoScenario.OFFLINE) offline() else Result.success(Unit)
    }

    private inner class DemoChild : ChildRepository {
        override fun overview(): Flow<Load<ChildOverview>> =
            combine(scenario, policies, childSync) { scenario, policies, sync ->
                ChildOverview(
                    guardianName = Fixtures.GUARDIAN,
                    lastSync = sync,
                    policy = policies.getValue(Fixtures.NAYA),
                    capability = ManagementCapability.UNMANAGED,
                    usage = usageUnder(scenario),
                ).under(scenario)
            }

        override fun auditEvents() = scenario.map { Fixtures.audit.under(it) }

        override suspend fun syncNow(): Result<Unit> {
            if (scenario.value == DemoScenario.OFFLINE) return offline()
            childSync.value = clock.instant()
            return Result.success(Unit)
        }
    }
}
