package id.nggr.familycontrol.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAndNavigationTest {
    private val binding = DeviceBinding("family-1", "principal-1", "Demo")
    private val parent = SessionState.Active(Role.PARENT, binding)
    private val child = SessionState.Active(Role.CHILD, binding)

    @Test
    fun `happy path reaches active only after enrollment`() {
        val onboarding = SessionState.ChoosingRole.reduce(SessionEvent.PickRole(Role.CHILD))!!
        val enrolling = onboarding.reduce(SessionEvent.AcceptDisclosure)!!
        assertEquals(SessionState.Enrolling(Role.CHILD), enrolling)
        assertEquals(child, enrolling.reduce(SessionEvent.Enrolled(Role.CHILD, binding)))
    }

    @Test
    fun `picking a role opens no role screen`() {
        val states = listOf(
            SessionState.ChoosingRole,
            SessionState.Onboarding(Role.PARENT),
            SessionState.Enrolling(Role.PARENT),
        )
        for (state in states) for (destination in Destination.entries) {
            assertFalse("$state $destination", AccessGuard.canOpen(state, destination))
        }
    }

    @Test
    fun `enrollment for the other role is rejected`() {
        assertNull(
            SessionState.Enrolling(Role.CHILD).reduce(SessionEvent.Enrolled(Role.PARENT, binding)),
        )
    }

    @Test
    fun `disclosure cannot be skipped`() {
        assertNull(SessionState.ChoosingRole.reduce(SessionEvent.Enrolled(Role.PARENT, binding)))
        assertNull(
            SessionState.Onboarding(Role.PARENT)
                .reduce(SessionEvent.Enrolled(Role.PARENT, binding)),
        )
    }

    @Test
    fun `active role cannot be changed by any event`() {
        val events = listOf(
            SessionEvent.PickRole(Role.PARENT),
            SessionEvent.AcceptDisclosure,
            SessionEvent.BackToRolePicker,
            SessionEvent.Enrolled(Role.PARENT, binding),
        )
        for (event in events) assertNull(child.reduce(event))
    }

    @Test
    fun `each role opens exactly its own destinations`() {
        for (destination in Destination.entries) {
            assertEquals(destination.role == Role.PARENT, AccessGuard.canOpen(parent, destination))
            assertEquals(destination.role == Role.CHILD, AccessGuard.canOpen(child, destination))
        }
    }

    @Test
    fun `child navigation ignores parent destinations`() {
        val start = NavStack.startFor(Role.CHILD)
        assertEquals(start, start.open(child, Destination.PARENT_RULES))
    }

    @Test
    fun `tabs do not pile up and back returns home`() {
        val stack = NavStack.startFor(Role.PARENT)
            .open(parent, Destination.PARENT_ACTIVITY)
            .open(parent, Destination.PARENT_SETTINGS)
            .open(parent, Destination.PARENT_PRIVACY)
        assertEquals(Destination.PARENT_SETTINGS, stack.back().current)
        assertEquals(Destination.PARENT_HOME, stack.back().back().current)
        assertFalse(stack.back().back().back().canGoBack)
    }

    @Test
    fun `restoring a stack of the other role falls back to home`() {
        val saved = listOf(Destination.PARENT_HOME, Destination.PARENT_RULES)
        assertEquals(NavStack.startFor(Role.CHILD), NavStack.restore(child, saved))
        assertEquals(saved, NavStack.restore(parent, saved).entries)
        assertTrue(Destination.tabsOf(Role.CHILD).size == 3)
    }
}
