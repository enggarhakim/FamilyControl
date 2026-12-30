package id.nggr.familycontrol

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import id.nggr.familycontrol.data.DataStoreSessionStore
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.SessionStore
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Example states a demo build can show. Production builds have no [DemoControls]. */
enum class DemoScenario { NORMAL, LOADING, EMPTY, PERMISSION_MISSING, OFFLINE, FAILED }

interface DemoControls {
    val invitationCode: String
    val approvalCode: String
    val scenario: StateFlow<DemoScenario>

    fun select(scenario: DemoScenario)
}

/** Background work and the visible notification of an enrolled child phone. */
interface Monitor {
    /** Starts for a child phone and stops for everything else. Safe to repeat. */
    fun onSession(session: SessionState)
}

/**
 * Each environment source set (demo, prod) provides exactly one `createEnvironment(app)`.
 * [monitor] is null when the build never reads real usage.
 */
class AppEnvironment(
    val name: String,
    val services: BackendServices,
    val demo: DemoControls?,
    val monitor: Monitor? = null,
)

/** Small explicit dependency container. */
class FamilyApp : Application() {
    lateinit var environment: AppEnvironment
        private set

    /** Created here because the real environment has to see the first activity start. */
    override fun onCreate() {
        super.onCreate()
        environment = createEnvironment(this)
        environment.monitor?.let { monitor ->
            MainScope().launch { sessionStore.state.distinctUntilChanged().collect(monitor::onSession) }
        }
    }

    val sessionStore: SessionStore by lazy {
        DataStoreSessionStore(
            PreferenceDataStoreFactory.create { preferencesDataStoreFile("session") },
            environment.name,
        )
    }
}
