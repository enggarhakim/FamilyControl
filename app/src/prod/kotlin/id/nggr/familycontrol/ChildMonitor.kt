package id.nggr.familycontrol

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestoreException
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import java.time.Duration
import kotlinx.coroutines.flow.first

/** Keeps a linked child phone sharing, and keeps that visible on the phone itself. */
class ChildMonitor(private val context: Context) : Monitor {
    override fun onSession(session: SessionState) {
        if (session is SessionState.Active && session.role == Role.CHILD) start() else stop()
    }

    private fun start() {
        val work = PeriodicWorkRequestBuilder<SyncWorker>(Duration.ofMinutes(30))
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work)
        showNotification()
    }

    fun stop() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION)
    }

    /** Since Android 14 it can be swiped away, so every sync shows it again. */
    @SuppressLint("MissingPermission") // Checked below. Lint does not follow the version check.
    fun showNotification() {
        val manager = NotificationManagerCompat.from(context)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.monitor_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = context.getString(R.string.monitor_channel_body) },
        )
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.monitor_text)
        manager.notify(
            NOTIFICATION,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.monitoring_on))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build(),
        )
    }

    companion object {
        const val WORK = "child-sync"
        const val NOTIFICATION = 1
        private const val CHANNEL = "monitoring"
    }
}

/** The server no longer knows this phone, so further attempts are pointless. */
fun Throwable.endsAccess(): Boolean = when (this) {
    is ApiException -> code == "FORBIDDEN"
    is FirebaseFirestoreException -> code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    else -> false
}

class SyncWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FamilyApp
        val monitor = ChildMonitor(app)
        val child = app.environment.services.child(app.sessionStore.state.first())
        if (child == null) {
            monitor.stop()
            return Result.success()
        }
        monitor.showNotification()
        val error = child.syncNow().exceptionOrNull() ?: return Result.success()
        return when {
            error.endsAccess() -> {
                monitor.stop()
                Result.success()
            }
            runAttemptCount < 2 -> Result.retry()
            // The next regular run tries again. Android keeps the events meanwhile.
            else -> Result.success()
        }
    }
}
