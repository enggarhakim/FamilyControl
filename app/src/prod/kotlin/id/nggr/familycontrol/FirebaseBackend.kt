package id.nggr.familycontrol

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Query
import id.nggr.familycontrol.domain.AuditEvent
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.ChildOverview
import id.nggr.familycontrol.domain.ChildRepository
import id.nggr.familycontrol.domain.DeviceBinding
import id.nggr.familycontrol.domain.DeviceOverview
import id.nggr.familycontrol.domain.EnrollmentGateway
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Invitation
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.ManagementCapability
import id.nggr.familycontrol.domain.ParentRepository
import id.nggr.familycontrol.domain.ResetGateway
import id.nggr.familycontrol.domain.RevokeResult
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.UnlinkCode
import id.nggr.familycontrol.domain.UsageDay
import id.nggr.familycontrol.domain.UsageReport
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Reads come straight from Firestore, limited by `firestore.rules`. Everything that grants,
 * changes or ends access goes through the Worker. Nothing here is a security decision.
 */
class FirebaseBackend(
    private val context: Context,
    firebase: FirebaseApp,
    private val googleSignIn: GoogleSignIn,
    apiUrl: String,
) : BackendServices, EnrollmentGateway, ResetGateway {
    private val auth = FirebaseAuth.getInstance(firebase)
    private val api = ApiClient(apiUrl)
    private val usage = UsageReader(context)
    private val sharing = SharingRecord(context)
    private val firestore = FirebaseFirestore.getInstance(firebase).apply {
        // Family data is not written to this phone's storage.
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
    }

    override val isConfigured = true
    override val clock: Clock = Clock.systemDefaultZone()
    override val enrollment: EnrollmentGateway = this
    override val resetGateway: ResetGateway = this

    private suspend fun signedInPost(path: String, body: JSONObject = JSONObject()): JSONObject {
        val user = checkNotNull(auth.currentUser) { "Not signed in" }
        val token = checkNotNull(user.getIdToken(false).await().token) { "No token" }
        return api.post(path, body, token)
    }

    override suspend fun signInGuardian() = attempt {
        val credential = GoogleAuthProvider.getCredential(googleSignIn.idToken(), null)
        val user = checkNotNull(auth.signInWithCredential(credential).await().user)
        try {
            val family = try {
                signedInPost("/v1/guardian/enroll")
            } catch (error: ApiException) {
                if (error.code != "DELETION_PENDING") throw error
                // An earlier deletion was interrupted. Finish it, then start with a new family.
                signedInPost("/v1/guardian/delete")
                signedInPost("/v1/guardian/enroll")
            }
            enrolled(Role.PARENT, family, user.uid)
        } catch (error: Exception) {
            // Without a family this sign-in is useless, so do not keep it.
            auth.signOut()
            throw error
        }
    }

    override suspend fun inspectInvitation(code: String): InvitationCheck {
        val answer = attempt { api.post("/v1/invitations/inspect", JSONObject().put("code", code)) }
            .getOrNull() ?: return InvitationCheck.Unavailable
        return when (answer.optString("result")) {
            "VALID" -> InvitationCheck.Valid(answer.getString("guardianName"))
            "INVALID" -> InvitationCheck.Invalid
            "EXPIRED" -> InvitationCheck.Expired
            "TOO_MANY_ATTEMPTS" -> InvitationCheck.TooManyAttempts
            else -> InvitationCheck.Unavailable
        }
    }

    override suspend fun acceptInvitation(code: String) = attempt {
        val body = JSONObject()
            .put("code", code)
            .put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("osVersion", "Android ${Build.VERSION.RELEASE}")
        val answer = api.post("/v1/invitations/accept", body)
        if (answer.optString("result") != "VALID") throw ApiException(answer.optString("result"))
        val user = checkNotNull(auth.signInWithCustomToken(answer.getString("token")).await().user)
        enrolled(Role.CHILD, answer, user.uid)
    }

    private fun enrolled(role: Role, answer: JSONObject, uid: String) = SessionEvent.Enrolled(
        role,
        DeviceBinding(answer.getString("familyId"), uid, answer.getString("displayName")),
    )

    override suspend fun revoke(
        session: SessionState.Active,
        approvalCode: String,
    ): RevokeResult {
        // A guardian phone holds no access of its own: signing out removes the account's token.
        if (session.role == Role.PARENT) return RevokeResult.REVOKED
        val answer = attempt { signedInPost("/v1/self/unlink", JSONObject().put("code", approvalCode)) }
        return when (answer.getOrNull()?.optString("result")) {
            "REVOKED" -> RevokeResult.REVOKED
            "NOT_AUTHORIZED" -> RevokeResult.NOT_AUTHORIZED
            else -> RevokeResult.FAILED
        }
    }

    override suspend fun clearRoleData(session: SessionState.Active) = attempt {
        auth.signOut()
        sharing.clear()
        // Only affects which account the sheet suggests next time.
        if (session.role == Role.PARENT) attempt { googleSignIn.forget() }
        Unit
    }

    override fun parent(session: SessionState): ParentRepository? =
        active(session, Role.PARENT)?.let { Parent(it.binding) }

    override fun child(session: SessionState): ChildRepository? =
        active(session, Role.CHILD)?.let { Child(it.binding) }

    private fun active(session: SessionState, role: Role) =
        (session as? SessionState.Active)?.takeIf { it.role == role }

    private fun familyOf(binding: DeviceBinding): DocumentReference =
        firestore.collection("families").document(binding.familyId)

    private fun DocumentReference.policy() = collection("policies").document("current")

    /** Starts one day early, because the other phone may be in another time zone. */
    private fun DocumentReference.usageDays(): Flow<Load<List<UsageDay>>> {
        val first = LocalDate.now(clock).minusDays(UsageReport.PERIOD_DAYS.toLong())
        return collection("usageDays").whereGreaterThanOrEqualTo("date", first.toString()).watch()
            .map { load -> load.mapValue { rows -> rows.documents.mapNotNull { it.toUsageDay() } } }
    }

    private fun DocumentReference.audit(): Flow<Load<List<AuditEvent>>> = collection("auditEvents")
        .orderBy("at", Query.Direction.DESCENDING).limit(50).watch()
        .map { load -> load.mapValue { rows -> rows.documents.mapNotNull { it.toAuditEvent() } } }

    private fun <T> Load<List<T>>.emptyIfNone(): Load<List<T>> =
        if (this is Load.Ready && value.isEmpty()) Load.Empty else this

    private inner class Parent(binding: DeviceBinding) : ParentRepository {
        private val devices: CollectionReference = familyOf(binding).collection("devices")

        /** The phones report every half hour. Their usage listeners stay open meanwhile. */
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun devices(): Flow<Load<List<DeviceOverview>>> = channelFlow {
            val phones = devices.whereEqualTo("enrollmentStatus", "ACTIVE").watch().stateIn(this)
            val usage = phones
                .map { load -> load.valueOrNull?.documents.orEmpty().map { it.id } }
                .distinctUntilChanged()
                .flatMapLatest { ids ->
                    if (ids.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        combine(ids.map { id -> devices.document(id).usageDays().map { id to it } }) { it.toMap() }
                    }
                }
            combine(phones, usage) { load, usage ->
                val today = LocalDate.now(clock)
                load.mapValue { rows ->
                    rows.documents.map {
                        val days = usage[it.id] ?: Load.Loading
                        DeviceOverview(it.toDeviceStatus(), usageLoad(it.getBoolean("usageAccess"), today, days))
                    }.sortedBy { it.status.childName }
                }.emptyIfNone()
            }.collect { send(it) }
        }

        override fun policy(deviceId: String): Flow<FamilyPolicy> =
            devices.document(deviceId).policy().watch().mapNotNull { it.valueOrNull?.toPolicy() }

        override suspend fun savePolicy(deviceId: String, policy: FamilyPolicy) = attempt {
            val rules = JSONObject()
                .put("version", policy.version)
                .put("dailyLimitMinutes", policy.dailyLimit?.toMinutes() ?: JSONObject.NULL)
                .put("bedtimeStart", policy.bedtime?.start?.toString() ?: JSONObject.NULL)
                .put("bedtimeEnd", policy.bedtime?.end?.toString() ?: JSONObject.NULL)
            signedInPost("/v1/devices/policy", device(deviceId).put("policy", rules))
            Unit
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun auditEvents(): Flow<Load<List<AuditEvent>>> = devices.watch()
            .map { load -> load.mapValue { rows -> rows.documents.map { it.id } } }
            .distinctUntilChanged()
            .flatMapLatest { load ->
                val ids = load.valueOrNull
                if (ids.isNullOrEmpty()) {
                    flowOf(load.mapValue { emptyList<AuditEvent>() }.emptyIfNone())
                } else {
                    combine(ids.map { devices.document(it).audit() }) { perDevice ->
                        merge(perDevice.toList())
                    }
                }
            }

        /** Any missing part is shown as a problem instead of a shorter history. */
        private fun merge(parts: List<Load<List<AuditEvent>>>): Load<List<AuditEvent>> {
            val events = parts.flatMap { it.valueOrNull.orEmpty() }.sortedByDescending { it.at }
            return when (val problem = parts.find { it !is Load.Ready }) {
                null -> Load.Ready(events).emptyIfNone()
                is Load.Offline -> Load.Offline(events.takeIf { it.isNotEmpty() })
                else -> problem
            }
        }

        override suspend fun createInvitation() = attempt {
            val answer = signedInPost("/v1/invitations/create")
            Invitation(
                answer.getString("code"),
                answer.getString("guardianName"),
                Instant.parse(answer.getString("expiresAt")),
            )
        }

        override suspend fun createUnlinkCode(deviceId: String) = attempt {
            val answer = signedInPost("/v1/devices/unlink-code", device(deviceId))
            UnlinkCode(
                deviceId,
                answer.getString("code"),
                Instant.parse(answer.getString("expiresAt")),
            )
        }

        override suspend fun revokeDevice(deviceId: String) = attempt {
            signedInPost("/v1/devices/revoke", device(deviceId))
            Unit
        }

        override suspend fun deleteFamily() = attempt {
            signedInPost("/v1/guardian/delete")
            // Firebase may ask for a recent sign-in. The family data is gone in either case.
            attempt { auth.currentUser?.delete()?.await() }
            Unit
        }

        private fun device(deviceId: String) = JSONObject().put("deviceId", deviceId)
    }

    private inner class Child(binding: DeviceBinding) : ChildRepository {
        private val family = familyOf(binding)
        private val device =
            family.collection("devices").document(binding.principalId.removePrefix("device_"))
        private val deviceId = device.id

        /** Days that were already shared, plus today as this phone measures it right now. */
        private fun shownUsage(): Flow<Load<UsageReport>> =
            combine(device.usageDays(), usage.today { sharing.since(deviceId, it) }) { shared, today ->
                if (today == null) return@combine Load.PermissionMissing
                val days = shared.valueOrNull.orEmpty().filter { it.date != today.date } + today
                Load.Ready(UsageReport.lastSevenDays(today.date, days))
            }

        override fun overview(): Flow<Load<ChildOverview>> =
            combine(
                family.watch(), device.watch(), device.policy().watch(), shownUsage(),
            ) { family, device, policy, usage ->
                val parts = listOf(family, device, policy)
                val overview = ChildOverview(
                    guardianName = family.valueOrNull?.getString("guardianName").orEmpty(),
                    lastSync = device.valueOrNull?.toDeviceStatus()?.lastSync,
                    policy = policy.valueOrNull?.toPolicy() ?: NoRules,
                    capability = ManagementCapability.UNMANAGED,
                    usage = usage,
                )
                when {
                    Load.AccessEnded in parts -> Load.AccessEnded
                    Load.Failed in parts -> Load.Failed
                    parts.all { it is Load.Ready } -> Load.Ready(overview)
                    // A phone without a connection must not claim that no rules exist.
                    parts.all { it.valueOrNull != null } -> Load.Offline(overview)
                    else -> Load.Offline(null)
                }
            }

        override fun auditEvents() = device.audit().map { it.emptyIfNone() }

        override suspend fun syncNow() = attempt {
            val battery = context.getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
            val now = Instant.now()
            val allowed = usage.isAllowed()
            val status = mapOf(
                "batteryPercent" to battery,
                "usageAccess" to allowed,
                "lastSeenAt" to FieldValue.serverTimestamp(),
            )
            // Without a connection Firestore waits forever instead of failing.
            withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                device.update(status).await()
                true
            } ?: throw IOException("No answer")
            // Recorded even without the permission: nothing from before the pairing is ever sent.
            val since = sharing.since(deviceId, now)
            if (allowed) sendUsage(since, now)
        }

        /** Repeats the last sent day, which was not over yet, and adds the days after it. */
        private suspend fun sendUsage(since: Instant, now: Instant) {
            val today = now.atZone(clock.zone).toLocalDate()
            val first = maxOf(
                sharing.sentThrough(deviceId) ?: since.atZone(clock.zone).toLocalDate(),
                today.minusDays(UsageReport.PERIOD_DAYS - 1L),
            ).coerceAtMost(today) // The clock may have been set back.
            for (day in usage.days(first, since, now)) {
                signedInPost("/v1/self/usage", day.toJson())
                sharing.markSent(deviceId, day.date)
            }
        }
    }

    private companion object {
        const val SYNC_TIMEOUT_MS = 15_000L
    }
}
