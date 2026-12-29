package id.nggr.familycontrol.domain

/** The two mutually exclusive device roles inside the single APK. */
enum class Role { PARENT, CHILD }

/**
 * Where this installation is in its lifecycle.
 *
 * The role in [Onboarding] and [Enrolling] is only a preference picked on the first screen. It
 * grants nothing. Only [Active], produced by a successful enrollment, opens role screens, and a
 * real backend must still verify every operation.
 */
sealed interface SessionState {
    data object ChoosingRole : SessionState

    data class Onboarding(val role: Role) : SessionState

    data class Enrolling(val role: Role) : SessionState

    data class Active(val role: Role, val binding: DeviceBinding) : SessionState
}

/** Non-secret identifiers of an enrollment. Credentials never belong here. */
data class DeviceBinding(val familyId: String, val principalId: String, val displayName: String)

sealed interface SessionEvent {
    data class PickRole(val role: Role) : SessionEvent

    data object AcceptDisclosure : SessionEvent

    data object BackToRolePicker : SessionEvent

    /** Issued by the enrollment gateway, never built from user input. */
    data class Enrolled(val role: Role, val binding: DeviceBinding) : SessionEvent
}

/** Pure transition function. Returns null when the event is not allowed in the current state. */
fun SessionState.reduce(event: SessionEvent): SessionState? = when (this) {
    SessionState.ChoosingRole ->
        if (event is SessionEvent.PickRole) SessionState.Onboarding(event.role) else null

    is SessionState.Onboarding -> when (event) {
        SessionEvent.AcceptDisclosure -> SessionState.Enrolling(role)
        SessionEvent.BackToRolePicker -> SessionState.ChoosingRole
        else -> null
    }

    is SessionState.Enrolling -> when (event) {
        SessionEvent.BackToRolePicker -> SessionState.ChoosingRole
        // An enrollment for another role must never be able to upgrade this installation.
        is SessionEvent.Enrolled ->
            if (event.role == role) SessionState.Active(role, event.binding) else null
        else -> null
    }

    // Leaving Active is only possible through SecureReset.
    is SessionState.Active -> null
}
