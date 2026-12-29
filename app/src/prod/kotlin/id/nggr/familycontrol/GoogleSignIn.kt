package id.nggr.familycontrol

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.lang.ref.WeakReference

/** Asks for a Google account through Android's own account sheet. */
class GoogleSignIn(app: Application, private val webClientId: String) :
    Application.ActivityLifecycleCallbacks {
    private val manager = CredentialManager.create(app)

    /** The sheet needs the visible activity. Held weakly and dropped as soon as it stops. */
    private var visible = WeakReference<Activity>(null)

    init {
        app.registerActivityLifecycleCallbacks(this)
    }

    suspend fun idToken(): String {
        val activity = checkNotNull(visible.get()) { "No visible activity" }
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = manager.getCredential(activity, request).credential
        check(credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected credential type"
        }
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }

    suspend fun forget() = manager.clearCredentialState(ClearCredentialStateRequest())

    override fun onActivityStarted(activity: Activity) {
        visible = WeakReference(activity)
    }

    override fun onActivityStopped(activity: Activity) {
        if (visible.get() === activity) visible.clear()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
