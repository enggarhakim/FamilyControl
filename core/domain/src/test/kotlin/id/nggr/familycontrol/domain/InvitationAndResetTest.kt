package id.nggr.familycontrol.domain

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private class MovableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    override fun instant(): Instant = now
}

class InvitationAndResetTest {
    private val clock = MovableClock(Instant.parse("2026-12-29T07:00:00Z"))
    private val ledger = InvitationLedger(clock)

    @Test
    fun `invitation works once`() {
        ledger.issue("123456", "Ibu")
        assertEquals(InvitationCheck.Valid("Ibu"), ledger.check("123456"))
        assertEquals(InvitationCheck.Valid("Ibu"), ledger.redeem("123456"))
        assertEquals(InvitationCheck.Invalid, ledger.redeem("123456"))
    }

    @Test
    fun `invitation expires`() {
        ledger.issue("123456", "Ibu")
        clock.now += Duration.ofMinutes(10)
        assertEquals(InvitationCheck.Expired, ledger.redeem("123456"))
    }

    @Test
    fun `guessing is locked even for the right code`() {
        ledger.issue("123456", "Ibu")
        repeat(5) { assertEquals(InvitationCheck.Invalid, ledger.check("00000$it")) }
        assertEquals(InvitationCheck.TooManyAttempts, ledger.check("123456"))
    }

    @Test
    fun `code format`() {
        assertFalse(InvitationLedger.isWellFormed("12345"))
        assertFalse(InvitationLedger.isWellFormed("12345a"))
        assertFalse(InvitationLedger.isWellFormed("\u0661\u0662\u0663\u0664\u0665\u0666"))
    }

    private class FakeStore(initial: SessionState) : SessionStore {
        override val state = MutableStateFlow(initial)

        override suspend fun save(state: SessionState) {
            this.state.value = state
        }
    }

    private class FakeGateway(
        val revokeResult: RevokeResult = RevokeResult.REVOKED,
        val clearOk: Boolean = true,
    ) : ResetGateway {
        val calls = mutableListOf<String>()

        override suspend fun revoke(
            session: SessionState.Active,
            approvalCode: String,
        ): RevokeResult {
            calls += "revoke $approvalCode"
            return revokeResult
        }

        override suspend fun clearRoleData(session: SessionState.Active): Result<Unit> {
            calls += "clear"
            return if (clearOk) Result.success(Unit) else Result.failure(IllegalStateException())
        }
    }

    private val active = SessionState.Active(Role.CHILD, DeviceBinding("f", "p", "n"))

    private fun reset(gateway: FakeGateway, store: FakeStore) =
        runBlocking { SecureReset(gateway, store).run(active, "code") }

    @Test
    fun `reset revokes before clearing and then forgets the role`() {
        val store = FakeStore(active)
        val gateway = FakeGateway()
        assertEquals(ResetResult.DONE, reset(gateway, store))
        assertEquals(listOf("revoke code", "clear"), gateway.calls)
        assertEquals(SessionState.ChoosingRole, store.state.value)
    }

    @Test
    fun `any failed step keeps the enrollment`() {
        val cases = mapOf(
            FakeGateway(RevokeResult.NOT_AUTHORIZED) to ResetResult.NOT_AUTHORIZED,
            FakeGateway(RevokeResult.FAILED) to ResetResult.REVOKE_FAILED,
            FakeGateway(clearOk = false) to ResetResult.CLEAR_FAILED,
        )
        for ((gateway, expected) in cases) {
            val store = FakeStore(active)
            assertEquals(expected, reset(gateway, store))
            assertEquals(active, store.state.value)
        }
    }

    @Test
    fun `unauthorized reset clears nothing`() {
        val gateway = FakeGateway(RevokeResult.NOT_AUTHORIZED)
        reset(gateway, FakeStore(active))
        assertEquals(listOf("revoke code"), gateway.calls)
    }
}
