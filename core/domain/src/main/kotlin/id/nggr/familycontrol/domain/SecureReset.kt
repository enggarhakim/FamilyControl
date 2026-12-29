package id.nggr.familycontrol.domain

/** Backend and local clean-up needed before an installation may change its role. */
interface ResetGateway {
    /**
     * Ends running sessions and the device's access. For a child device the approval code from
     * the guardian is checked in the same step, so a check can never pass without revoking.
     * Must be safe to repeat.
     */
    suspend fun revoke(session: SessionState.Active, approvalCode: String): RevokeResult

    /** Deletes all data stored for the role on this phone. */
    suspend fun clearRoleData(session: SessionState.Active): Result<Unit>
}

enum class RevokeResult { REVOKED, NOT_AUTHORIZED, FAILED }

enum class ResetResult { DONE, NOT_AUTHORIZED, REVOKE_FAILED, CLEAR_FAILED }

/**
 * The only way out of an active role.
 *
 * Access is revoked first. If that fails the enrollment is kept, so a phone can never look
 * unlinked while its old credential still works.
 */
class SecureReset(private val gateway: ResetGateway, private val store: SessionStore) {
    suspend fun run(session: SessionState.Active, approvalCode: String): ResetResult {
        when (gateway.revoke(session, approvalCode)) {
            RevokeResult.REVOKED -> Unit
            RevokeResult.NOT_AUTHORIZED -> return ResetResult.NOT_AUTHORIZED
            RevokeResult.FAILED -> return ResetResult.REVOKE_FAILED
        }
        if (gateway.clearRoleData(session).isFailure) return ResetResult.CLEAR_FAILED
        store.save(SessionState.ChoosingRole)
        return ResetResult.DONE
    }
}
