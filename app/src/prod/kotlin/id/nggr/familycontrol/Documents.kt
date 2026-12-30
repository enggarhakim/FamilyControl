package id.nggr.familycontrol

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import id.nggr.familycontrol.domain.AppUsage
import id.nggr.familycontrol.domain.AuditEvent
import id.nggr.familycontrol.domain.AuditType
import id.nggr.familycontrol.domain.BedtimeWindow
import id.nggr.familycontrol.domain.DeviceStatus
import id.nggr.familycontrol.domain.FamilyPolicy
import id.nggr.familycontrol.domain.Load
import id.nggr.familycontrol.domain.UsageDay
import id.nggr.familycontrol.domain.UsageReport
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Live document. The rules check membership again on the server for every listener. */
fun DocumentReference.watch(): Flow<Load<DocumentSnapshot>> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        trySend(
            when {
                snapshot == null -> error.toLoad()
                !snapshot.metadata.isFromCache -> Load.Ready(snapshot)
                else -> Load.Offline(snapshot.takeIf { it.exists() })
            },
        )
    }
    awaitClose { registration.remove() }
}

fun Query.watch(): Flow<Load<QuerySnapshot>> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        trySend(
            when {
                snapshot == null -> error.toLoad()
                !snapshot.metadata.isFromCache -> Load.Ready(snapshot)
                else -> Load.Offline(snapshot.takeUnless { it.isEmpty })
            },
        )
    }
    awaitClose { registration.remove() }
}

private fun FirebaseFirestoreException?.toLoad(): Load<Nothing> = when (this?.code) {
    FirebaseFirestoreException.Code.PERMISSION_DENIED,
    FirebaseFirestoreException.Code.UNAUTHENTICATED,
    -> Load.AccessEnded
    else -> Load.Failed
}

fun <T, R> Load<T>.mapValue(change: (T) -> R): Load<R> = when (this) {
    is Load.Ready -> Load.Ready(change(value))
    is Load.Offline -> Load.Offline(cached?.let(change))
    Load.Loading -> Load.Loading
    Load.Empty -> Load.Empty
    Load.PermissionMissing -> Load.PermissionMissing
    Load.Failed -> Load.Failed
    Load.AccessEnded -> Load.AccessEnded
}

val <T> Load<T>.valueOrNull: T?
    get() = when (this) {
        is Load.Ready -> value
        is Load.Offline -> cached
        else -> null
    }

val NoRules = FamilyPolicy(version = 0, dailyLimit = null, bedtime = null)

/** Null when an entry is not what the Worker writes. A partial day would look like less usage. */
fun parseUsageDay(date: String?, apps: Any?): UsageDay? = runCatching {
    UsageDay(
        LocalDate.parse(date),
        (apps as List<*>).map { entry ->
            val app = entry as Map<*, *>
            AppUsage(
                packageName = app["packageName"] as String,
                displayName = app["name"] as String,
                foreground = Duration.ofMillis((app["foregroundMs"] as Number).toLong()),
            )
        },
    )
}.getOrNull()

fun DocumentSnapshot.toUsageDay(): UsageDay? = parseUsageDay(getString("date"), get("apps"))

/**
 * What a guardian sees. [access] is what the phone last reported about its permission: null
 * before the first report.
 */
fun usageLoad(access: Boolean?, today: LocalDate, days: Load<List<UsageDay>>): Load<UsageReport> =
    when {
        access == false -> Load.PermissionMissing
        days.valueOrNull?.isEmpty() == true -> Load.Empty
        else -> days.mapValue { UsageReport.lastSevenDays(today, it) }
    }

fun DocumentSnapshot.toDeviceStatus() = DeviceStatus(
    id = id,
    childName = getString("displayName").orEmpty(),
    model = getString("osVersion").orEmpty(),
    batteryPercent = getLong("batteryPercent")?.toInt(),
    lastSync = getTimestamp("lastSeenAt")?.toInstant(),
)

/** Values from a newer app version that this one cannot represent are not guessed. */
fun parsePolicy(version: Long?, limitMinutes: Long?, start: String?, end: String?): FamilyPolicy? =
    runCatching {
        FamilyPolicy(
            version = (version ?: 0).toInt(),
            dailyLimit = limitMinutes?.let(Duration::ofMinutes),
            bedtime = if (start == null || end == null) {
                null
            } else {
                BedtimeWindow(LocalTime.parse(start), LocalTime.parse(end))
            },
        )
    }.getOrNull()

fun DocumentSnapshot.toPolicy(): FamilyPolicy? = if (!exists()) {
    NoRules
} else {
    parsePolicy(
        getLong("version"),
        getLong("dailyLimitMinutes"),
        getString("bedtimeStart"),
        getString("bedtimeEnd"),
    )
}

fun DocumentSnapshot.toAuditEvent(): AuditEvent? {
    val type = AuditType.entries.find { it.name == getString("type") } ?: return null
    val at = getTimestamp("at")?.toInstant() ?: return null
    return AuditEvent(id, type, getString("actor").orEmpty(), at)
}
