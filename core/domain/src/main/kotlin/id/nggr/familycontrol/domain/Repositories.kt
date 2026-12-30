package id.nggr.familycontrol.domain

import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Result of asking for data, with every state the UI has to show. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>

    data class Ready<T>(val value: T) : Load<T>

    /** Nothing was received yet. */
    data object Empty : Load<Nothing>

    /** The child has not granted, or has revoked, the usage access permission. */
    data object PermissionMissing : Load<Nothing>

    /** This phone has no connection. [cached] is the last known value, if any. */
    data class Offline<T>(val cached: T?) : Load<T>

    data object Failed : Load<Nothing>

    /** The server ended this phone's access. */
    data object AccessEnded : Load<Nothing>
}

data class DeviceStatus(
    val id: String,
    val childName: String,
    val model: String,
    val batteryPercent: Int?,
    val lastSync: Instant?,
)

data class DeviceOverview(val status: DeviceStatus, val usage: Load<UsageReport>)

enum class AuditType {
    DEVICE_PAIRED,
    DEVICE_UNLINKED,
    POLICY_CHANGED,
    SHARING_REQUESTED,
    SHARING_DECLINED,
}

/** Lets one child phone unlink itself while the guardian is present. */
data class UnlinkCode(val deviceId: String, val code: String, val expiresAt: Instant)

data class AuditEvent(val id: String, val type: AuditType, val actor: String, val at: Instant)

/** Operations available only to an enrolled guardian. */
interface ParentRepository {
    fun devices(): Flow<Load<List<DeviceOverview>>>

    fun policy(deviceId: String): Flow<FamilyPolicy>

    suspend fun savePolicy(deviceId: String, policy: FamilyPolicy): Result<Unit>

    fun auditEvents(): Flow<Load<List<AuditEvent>>>

    suspend fun createInvitation(): Result<Invitation>

    suspend fun createUnlinkCode(deviceId: String): Result<UnlinkCode>

    /** Ends a phone's access at once, for example after it was lost. */
    suspend fun revokeDevice(deviceId: String): Result<Unit>

    /** Removes the family with all its phones and data. Must be safe to repeat. */
    suspend fun deleteFamily(): Result<Unit>
}

data class ChildOverview(
    val guardianName: String,
    val lastSync: Instant?,
    val policy: FamilyPolicy,
    val capability: ManagementCapability,
    val usage: Load<UsageReport>,
)

/** Operations available to a child device. It exposes no way to change rules or other devices. */
interface ChildRepository {
    fun overview(): Flow<Load<ChildOverview>>

    fun auditEvents(): Flow<Load<List<AuditEvent>>>

    suspend fun syncNow(): Result<Unit>
}

/** Turns an onboarding choice into an authorized enrollment. */
interface EnrollmentGateway {
    suspend fun signInGuardian(): Result<SessionEvent.Enrolled>

    /** Identifies the guardian behind an invitation so the child can check before accepting. */
    suspend fun inspectInvitation(code: String): InvitationCheck

    suspend fun acceptInvitation(code: String): Result<SessionEvent.Enrolled>
}

interface SessionStore {
    val state: Flow<SessionState>

    suspend fun save(state: SessionState)
}

/** Everything role-specific. The app gets one instance per build environment. */
interface BackendServices {
    /** False when this build has no backend, so the UI must not offer enrollment. */
    val isConfigured: Boolean
    val clock: Clock
    val enrollment: EnrollmentGateway
    val resetGateway: ResetGateway

    /** Null unless [session] is an active enrollment as guardian. */
    fun parent(session: SessionState): ParentRepository?

    /** Null unless [session] is an active enrollment as child. */
    fun child(session: SessionState): ChildRepository?
}
