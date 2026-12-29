package id.nggr.familycontrol.domain

import java.time.Clock
import java.time.Duration
import java.time.Instant

data class Invitation(val code: String, val guardianName: String, val expiresAt: Instant)

sealed interface InvitationCheck {
    data class Valid(val guardianName: String) : InvitationCheck

    /** Unknown and already used codes look the same so that guessing reveals nothing. */
    data object Invalid : InvitationCheck

    data object Expired : InvitationCheck

    data object TooManyAttempts : InvitationCheck

    /** The server could not be asked. Says nothing about the code. */
    data object Unavailable : InvitationCheck
}

/**
 * Rules for short-lived, single-use invitations.
 *
 * Used by the demo only. For real families `backend/worker/src/service.js` owns these rules, and a
 * client-side result never grants access.
 */
class InvitationLedger(
    private val clock: Clock,
    private val validity: Duration = Duration.ofMinutes(10),
    private val maxFailures: Int = 5,
    private val lockout: Duration = Duration.ofMinutes(15),
) {
    private val open = mutableMapOf<String, Invitation>()
    private var failures = 0
    private var lockedUntil: Instant = Instant.MIN

    @Synchronized
    fun issue(
        code: String,
        guardianName: String,
        validFor: Duration = validity,
    ): Invitation {
        require(isWellFormed(code)) { "Code must have $CODE_LENGTH digits" }
        val invitation = Invitation(code, guardianName, clock.instant() + validFor)
        open[code] = invitation
        return invitation
    }

    @Synchronized
    fun check(code: String): InvitationCheck {
        val now = clock.instant()
        if (now < lockedUntil) return InvitationCheck.TooManyAttempts
        val invitation = open[code]
        return when {
            invitation == null -> {
                registerFailure(now)
                InvitationCheck.Invalid
            }
            now >= invitation.expiresAt -> InvitationCheck.Expired
            else -> InvitationCheck.Valid(invitation.guardianName)
        }
    }

    /** Consumes the invitation. A second call with the same code is rejected. */
    @Synchronized
    fun redeem(code: String): InvitationCheck {
        val result = check(code)
        if (result is InvitationCheck.Valid) {
            open.remove(code)
            failures = 0
        }
        return result
    }

    private fun registerFailure(now: Instant) {
        failures++
        if (failures >= maxFailures) {
            failures = 0
            lockedUntil = now + lockout
        }
    }

    companion object {
        const val CODE_LENGTH = 6

        fun isWellFormed(code: String): Boolean =
            code.length == CODE_LENGTH && code.all { it in '0'..'9' }
    }
}
