package id.nggr.familycontrol

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import id.nggr.familycontrol.data.DataStoreSessionStore
import id.nggr.familycontrol.domain.BackendServices
import id.nggr.familycontrol.domain.SessionStore
import kotlinx.coroutines.flow.StateFlow

/** Example states a demo build can show. Production builds have no [DemoControls]. */
enum class DemoScenario { NORMAL, LOADING, EMPTY, PERMISSION_MISSING, OFFLINE, FAILED }

interface DemoControls {
    val invitationCode: String
    val approvalCode: String
    val scenario: StateFlow<DemoScenario>

    fun select(scenario: DemoScenario)
}

/** Each environment source set (demo, prod) provides exactly one `createEnvironment()`. */
class AppEnvironment(val name: String, val services: BackendServices, val demo: DemoControls?)

/** Small explicit dependency container. */
class FamilyApp : Application() {
    val environment: AppEnvironment by lazy { createEnvironment() }

    val sessionStore: SessionStore by lazy {
        DataStoreSessionStore(
            PreferenceDataStoreFactory.create { preferencesDataStoreFile("session") },
            environment.name,
        )
    }
}
