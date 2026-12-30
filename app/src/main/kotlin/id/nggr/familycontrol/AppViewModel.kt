package id.nggr.familycontrol

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.nggr.familycontrol.domain.Destination
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.NavStack
import id.nggr.familycontrol.domain.ResetResult
import id.nggr.familycontrol.domain.SecureReset
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.SessionStore
import id.nggr.familycontrol.domain.reduce
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Progress of the form on screen: enrollment or reset. */
data class FormStatus(
    val busy: Boolean = false,
    @param:StringRes val error: Int? = null,
    val guardianName: String? = null,
)

data class AppUi(
    /** Null until the stored state has been read. */
    val session: SessionState? = null,
    val controller: RoleController? = null,
    val nav: NavStack? = null,
    val form: FormStatus = FormStatus(),
)

class AppViewModel(
    private val environment: AppEnvironment,
    private val store: SessionStore,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val services = environment.services
    private val _ui = MutableStateFlow(AppUi())
    val ui = _ui.asStateFlow()

    val canEnroll: Boolean get() = services.isConfigured
    val demo: DemoControls? get() = environment.demo

    /** True when this build reads real usage and therefore needs Android permissions. */
    val readsUsage: Boolean get() = environment.monitor != null

    /** Shows the notification again, for example after the child allowed notifications. */
    fun refreshMonitoring() {
        _ui.value.session?.let { environment.monitor?.onSession(it) }
    }

    private var roleScope: CoroutineScope? = null

    init {
        viewModelScope.launch { store.state.collect(::onSession) }
    }

    private fun onSession(session: SessionState) {
        if (session == _ui.value.session) return
        roleScope?.cancel()
        roleScope = null
        if (session !is SessionState.Active) {
            saved.remove<ArrayList<String>>(NAV_KEY)
            _ui.value = AppUi(session)
            return
        }
        val scope = CoroutineScope(
            viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext.job),
        )
        roleScope = scope
        val controller = services.parent(session)?.let { ParentController(it, services.clock, scope) }
            ?: services.child(session)?.let { ChildController(it, services.clock, scope) }
        val savedNav = saved.get<ArrayList<String>>(NAV_KEY).orEmpty()
            .mapNotNull { name -> Destination.entries.find { it.name == name } }
        _ui.value = AppUi(session, controller, NavStack.restore(session, savedNav))
    }

    fun send(event: SessionEvent) {
        val next = _ui.value.session?.reduce(event) ?: return
        viewModelScope.launch { store.save(next) }
    }

    fun open(destination: Destination) = navigate { session, nav -> nav.open(session, destination) }

    fun back() = navigate { _, nav -> nav.back() }

    private fun navigate(change: (SessionState, NavStack) -> NavStack) {
        _ui.update { ui ->
            val session = ui.session ?: return
            val nav = change(session, ui.nav ?: return)
            saved[NAV_KEY] = ArrayList(nav.entries.map { it.name })
            ui.copy(nav = nav, form = FormStatus())
        }
    }

    fun signInGuardian() = submit {
        enroll(services.enrollment.signInGuardian())
    }

    fun checkInvitation(code: String) = submit {
        when (val check = services.enrollment.inspectInvitation(code)) {
            is InvitationCheck.Valid -> FormStatus(guardianName = check.guardianName)
            InvitationCheck.Invalid -> FormStatus(error = R.string.pair_invalid)
            InvitationCheck.Expired -> FormStatus(error = R.string.pair_expired)
            InvitationCheck.TooManyAttempts -> FormStatus(error = R.string.pair_locked)
            InvitationCheck.Unavailable -> FormStatus(error = R.string.pair_unavailable)
        }
    }

    fun acceptInvitation(code: String) = submit {
        enroll(services.enrollment.acceptInvitation(code))
    }

    fun clearForm() = _ui.update { it.copy(form = FormStatus()) }

    fun reset(approvalCode: String) = submit { leaveRole(approvalCode) }

    /** The phone keeps its role until the server confirms that everything is gone. */
    fun deleteFamily() = submit {
        val deleted = services.parent(_ui.value.session ?: SessionState.ChoosingRole)?.deleteFamily()
        if (deleted?.isSuccess == true) leaveRole("") else FormStatus(error = R.string.delete_failed)
    }

    private suspend fun leaveRole(approvalCode: String): FormStatus {
        val session = _ui.value.session as? SessionState.Active ?: return FormStatus()
        return when (SecureReset(services.resetGateway, store).run(session, approvalCode)) {
            ResetResult.DONE -> FormStatus()
            ResetResult.NOT_AUTHORIZED -> FormStatus(error = R.string.reset_unauthorized)
            ResetResult.REVOKE_FAILED -> FormStatus(error = R.string.reset_revoke_failed)
            ResetResult.CLEAR_FAILED -> FormStatus(error = R.string.reset_clear_failed)
        }
    }

    private suspend fun enroll(result: Result<SessionEvent.Enrolled>): FormStatus {
        val next = result.getOrNull()?.let { _ui.value.session?.reduce(it) }
            ?: return FormStatus(error = R.string.enroll_failed)
        store.save(next)
        return FormStatus()
    }

    private fun submit(action: suspend () -> FormStatus) {
        if (_ui.value.form.busy) return
        _ui.update { it.copy(form = it.form.copy(busy = true, error = null)) }
        viewModelScope.launch {
            val status = action()
            _ui.update { it.copy(form = status) }
        }
    }

    companion object {
        private const val NAV_KEY = "nav"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FamilyApp
                AppViewModel(app.environment, app.sessionStore, createSavedStateHandle())
            }
        }
    }
}
