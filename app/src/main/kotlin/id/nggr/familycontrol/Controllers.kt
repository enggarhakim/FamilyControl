package id.nggr.familycontrol

import id.nggr.familycontrol.domain.AuditEvent
import id.nggr.familycontrol.domain.ChildOverview
import id.nggr.familycontrol.domain.ChildRepository
import id.nggr.familycontrol.domain.DeviceOverview
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Invitation
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.ParentRepository
import id.nggr.familycontrol.domain.UnlinkCode
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State holder of one role. It exists only while that role is enrolled: [AppViewModel] cancels
 * its scope on reset, so nothing of the previous role survives.
 */
sealed interface RoleController {
    val clock: Clock
    val audit: StateFlow<Load<List<AuditEvent>>>
}

private fun <T> Flow<Load<T>>.loadIn(scope: CoroutineScope): StateFlow<Load<T>> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), Load.Loading)

class ParentController(
    private val repository: ParentRepository,
    override val clock: Clock,
    private val scope: CoroutineScope,
) : RoleController {
    val devices: StateFlow<Load<List<DeviceOverview>>> = repository.devices().loadIn(scope)
    override val audit = repository.auditEvents().loadIn(scope)

    private val _selectedDevice = MutableStateFlow<String?>(null)
    val selectedDevice = _selectedDevice.asStateFlow()

    private val _invitation = MutableStateFlow<Invitation?>(null)
    val invitation = _invitation.asStateFlow()

    fun select(deviceId: String) {
        _selectedDevice.value = deviceId
    }

    fun policy(deviceId: String): Flow<FamilyPolicy> = repository.policy(deviceId)

    suspend fun savePolicy(deviceId: String, policy: FamilyPolicy): Boolean =
        repository.savePolicy(deviceId, policy.copy(version = policy.version + 1)).isSuccess

    private val _unlinkCode = MutableStateFlow<UnlinkCode?>(null)
    val unlinkCode = _unlinkCode.asStateFlow()

    /** True while a request runs, so a second tap cannot create another code. */
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _requestFailed = MutableStateFlow(false)
    val requestFailed = _requestFailed.asStateFlow()

    fun createInvitation() = request { repository.createInvitation().onSuccess { _invitation.value = it } }

    fun createUnlinkCode(deviceId: String) = request {
        repository.createUnlinkCode(deviceId).onSuccess { _unlinkCode.value = it }
    }

    fun revokeDevice(deviceId: String) = request { repository.revokeDevice(deviceId) }

    fun clearRequestError() {
        _requestFailed.value = false
    }

    private fun request(action: suspend () -> Result<*>) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        _requestFailed.value = false
        scope.launch {
            _requestFailed.value = action().isFailure
            _busy.value = false
        }
    }
}

class ChildController(
    private val repository: ChildRepository,
    override val clock: Clock,
    private val scope: CoroutineScope,
) : RoleController {
    val overview: StateFlow<Load<ChildOverview>> = repository.overview().loadIn(scope)
    override val audit = repository.auditEvents().loadIn(scope)

    private val _syncFailed = MutableStateFlow(false)
    val syncFailed = _syncFailed.asStateFlow()

    fun syncNow() {
        scope.launch { _syncFailed.value = repository.syncNow().isFailure }
    }
}
