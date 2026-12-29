package id.nggr.familycontrol

import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.EnrollmentGateway
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.ResetGateway
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState
import java.time.Clock

/** Phase 2 replaces this with Firebase. Until then every operation is refused. */
fun createEnvironment() = AppEnvironment("prod", UnconfiguredBackend, demo = null)

private object UnconfiguredBackend : BackendServices, EnrollmentGateway, ResetGateway {
    override val isConfigured = false
    override val clock: Clock = Clock.systemDefaultZone()
    override val enrollment: EnrollmentGateway = this
    override val resetGateway: ResetGateway = this

    override fun parent(session: SessionState) = null

    override fun child(session: SessionState) = null

    override suspend fun signInGuardian() = refuse<SessionEvent.Enrolled>()

    override suspend fun inspectInvitation(code: String) = InvitationCheck.Invalid

    override suspend fun acceptInvitation(code: String) = refuse<SessionEvent.Enrolled>()

    override suspend fun isAuthorized(session: SessionState.Active, approvalCode: String) = false

    override suspend fun revoke(session: SessionState.Active) = refuse<Unit>()

    override suspend fun clearRoleData(session: SessionState.Active) = refuse<Unit>()

    private fun <T> refuse(): Result<T> =
        Result.failure(IllegalStateException("Backend is not configured"))
}
