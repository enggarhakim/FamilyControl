package id.nggr.familycontrol

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.EnrollmentGateway
import id.nggr.familycontrol.domain.InvitationCheck
import id.nggr.familycontrol.domain.ResetGateway
import id.nggr.familycontrol.domain.RevokeResult
import id.nggr.familycontrol.domain.SessionEvent
import id.nggr.familycontrol.domain.SessionState
import java.time.Clock

fun createEnvironment(app: Application): AppEnvironment {
    val values = listOf(
        BuildConfig.API_URL,
        BuildConfig.FIREBASE_PROJECT_ID,
        BuildConfig.FIREBASE_APP_ID,
        BuildConfig.FIREBASE_API_KEY,
        BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )
    // Half a configuration is treated like none.
    if (values.any { it.isBlank() }) return AppEnvironment("prod", UnconfiguredBackend, demo = null)

    val firebase = FirebaseApp.initializeApp(
        app,
        FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .build(),
    )
    val signIn = GoogleSignIn(app, BuildConfig.GOOGLE_WEB_CLIENT_ID)
    return AppEnvironment(
        // A build for another project must not reuse this project's enrollment.
        "prod:${BuildConfig.FIREBASE_PROJECT_ID}",
        FirebaseBackend(app, firebase, signIn, BuildConfig.API_URL),
        demo = null,
        monitor = ChildMonitor(app),
    )
}

/** Refuses every operation, so a build without configuration can never pretend to work. */
private object UnconfiguredBackend : BackendServices, EnrollmentGateway, ResetGateway {
    override val isConfigured = false
    override val clock: Clock = Clock.systemDefaultZone()
    override val enrollment: EnrollmentGateway = this
    override val resetGateway: ResetGateway = this

    override fun parent(session: SessionState) = null

    override fun child(session: SessionState) = null

    override suspend fun signInGuardian() = refuse<SessionEvent.Enrolled>()

    override suspend fun inspectInvitation(code: String) = InvitationCheck.Unavailable

    override suspend fun acceptInvitation(code: String) = refuse<SessionEvent.Enrolled>()

    override suspend fun revoke(session: SessionState.Active, approvalCode: String) =
        RevokeResult.FAILED

    override suspend fun clearRoleData(session: SessionState.Active) = refuse<Unit>()

    private fun <T> refuse(): Result<T> =
        Result.failure(IllegalStateException("Backend is not configured"))
}
