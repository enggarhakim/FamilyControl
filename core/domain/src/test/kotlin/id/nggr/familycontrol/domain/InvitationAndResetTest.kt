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
        val authorized: Boolean = true,
        val revokeOk: Boolean = true,
        val clearOk: Boolean = true,
    ) : ResetGateway {
        val calls = mutableListOf<String>()

        private fun step(name: String, ok: Boolean): Result<Unit> {
            calls += name
            return if (ok) Result.success(Unit) else Result.failure(IllegalStateException(name))
        }

        override suspend fun isAuthorized(session: SessionState.Active, approvalCode: String) =
            authorized

        override suspend fun revoke(session: SessionState.Active) = step("revoke", revokeOk)

        override suspend fun clearRoleData(session: SessionState.Active) = step("clear", clearOk)
    }

    private val active = SessionState.Active(Role.CHILD, DeviceBinding("f", "p", "n"))

    private fun reset(gateway: FakeGateway, store: FakeStore) =
        runBlocking { SecureReset(gateway, store).run(active, "code") }

    @Test
    fun `reset revokes before clearing and then forgets the role`() {
        val store = FakeStore(active)
        val gateway = FakeGateway()
        assertEquals(ResetResult.DONE, reset(gateway, store))
        assertEquals(listOf("revoke", "clear"), gateway.calls)
        assertEquals(SessionState.ChoosingRole, store.state.value)
    }

    @Test
    fun `any failed step keeps the enrollment`() {
        val cases = mapOf(
            FakeGateway(authorized = false) to ResetResult.NOT_AUTHORIZED,
            FakeGateway(revokeOk = false) to ResetResult.REVOKE_FAILED,
            FakeGateway(clearOk = false) to ResetResult.CLEAR_FAILED,
        )
        for ((gateway, expected) in cases) {
            val store = FakeStore(active)
            assertEquals(expected, reset(gateway, store))
            assertEquals(active, store.state.value)
        }
    }

    @Test
    fun `unauthorized reset touches nothing`() {
        val gateway = FakeGateway(authorized = false)
        reset(gateway, FakeStore(active))
        assertEquals(emptyList<String>(), gateway.calls)
    }
}
