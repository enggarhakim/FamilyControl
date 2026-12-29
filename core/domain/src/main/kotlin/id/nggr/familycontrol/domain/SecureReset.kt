package id.nggr.familycontrol.domain

/** Backend and local clean-up needed before an installation may change its role. */
interface ResetGateway {
    /** For a child device, checks the approval code that the guardian generated. */
    suspend fun isAuthorized(session: SessionState.Active, approvalCode: String): Boolean

    /** Ends running sessions and revokes the device credential. Must be safe to repeat. */
    suspend fun revoke(session: SessionState.Active): Result<Unit>

    /** Deletes all data stored for the role on this phone. */
    suspend fun clearRoleData(session: SessionState.Active): Result<Unit>
}

enum class ResetResult { DONE, NOT_AUTHORIZED, REVOKE_FAILED, CLEAR_FAILED }

/**
 * The only way out of an active role.
 *
 * Access is revoked first. If that fails the enrollment is kept, so a phone can never look
 * unlinked while its old credential still works.
 */
class SecureReset(private val gateway: ResetGateway, private val store: SessionStore) {
    suspend fun run(session: SessionState.Active, approvalCode: String): ResetResult {
        if (!gateway.isAuthorized(session, approvalCode)) return ResetResult.NOT_AUTHORIZED
        if (gateway.revoke(session).isFailure) return ResetResult.REVOKE_FAILED
        if (gateway.clearRoleData(session).isFailure) return ResetResult.CLEAR_FAILED
        store.save(SessionState.ChoosingRole)
        return ResetResult.DONE
    }
}
