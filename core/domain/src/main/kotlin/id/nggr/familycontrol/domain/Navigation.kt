package id.nggr.familycontrol.domain

/** Every role screen, tagged with the only role that may open it. */
enum class Destination(val role: Role, val isTab: Boolean) {
    PARENT_HOME(Role.PARENT, true),
    PARENT_ACTIVITY(Role.PARENT, true),
    PARENT_RULES(Role.PARENT, true),
    PARENT_SETTINGS(Role.PARENT, true),
    PARENT_PAIRING(Role.PARENT, false),
    PARENT_DEVICES(Role.PARENT, false),
    PARENT_PRIVACY(Role.PARENT, false),
    PARENT_AUDIT(Role.PARENT, false),
    PARENT_RESET(Role.PARENT, false),
    PARENT_DELETE(Role.PARENT, false),
    CHILD_HOME(Role.CHILD, true),
    CHILD_RULES(Role.CHILD, true),
    CHILD_PRIVACY(Role.CHILD, true),
    CHILD_AUDIT(Role.CHILD, false),
    CHILD_RESET(Role.CHILD, false),
    ;

    companion object {
        fun homeOf(role: Role): Destination = tabsOf(role).first()

        fun tabsOf(role: Role): List<Destination> = entries.filter { it.role == role && it.isTab }
    }
}

object AccessGuard {
    /** Deny by default: only an active enrollment for the same role may open a destination. */
    fun canOpen(session: SessionState, destination: Destination): Boolean =
        session is SessionState.Active && session.role == destination.role
}

/** Immutable back stack. Forbidden destinations leave the stack unchanged. */
data class NavStack(val entries: List<Destination>) {
    val current: Destination get() = entries.last()
    val canGoBack: Boolean get() = entries.size > 1

    fun open(session: SessionState, destination: Destination): NavStack = when {
        !AccessGuard.canOpen(session, destination) -> this
        destination == current -> this
        destination.isTab -> {
            val home = Destination.homeOf(destination.role)
            NavStack(if (destination == home) listOf(home) else listOf(home, destination))
        }
        else -> NavStack(entries + destination)
    }

    fun back(): NavStack = if (canGoBack) NavStack(entries.dropLast(1)) else this

    companion object {
        fun startFor(role: Role) = NavStack(listOf(Destination.homeOf(role)))

        /** Restores a saved stack, falling back to home if any entry is not allowed. */
        fun restore(session: SessionState.Active, saved: List<Destination>): NavStack =
            if (saved.isNotEmpty() && saved.all { AccessGuard.canOpen(session, it) }) {
                NavStack(saved)
            } else {
                startFor(session.role)
            }
    }
}
