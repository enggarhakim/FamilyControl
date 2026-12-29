package id.nggr.familycontrol.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import id.nggr.familycontrol.domain.DeviceBinding
import id.nggr.familycontrol.domain.Role
import id.nggr.familycontrol.domain.SessionState
import id.nggr.familycontrol.domain.SessionStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Remembers the lifecycle state between launches. Holds no secrets.
 *
 * State written by another environment is ignored, so a demo enrollment can never carry over
 * into a production build installed on top of it. Unreadable state falls back to role picking.
 */
class DataStoreSessionStore(
    private val dataStore: DataStore<Preferences>,
    private val environment: String,
) : SessionStore {
    override val state: Flow<SessionState> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map(::read)

    override suspend fun save(state: SessionState) {
        dataStore.edit { prefs ->
            prefs.clear()
            prefs[ENVIRONMENT] = environment
            when (state) {
                SessionState.ChoosingRole -> Unit
                is SessionState.Onboarding -> prefs.put(STAGE_ONBOARDING, state.role)
                is SessionState.Enrolling -> prefs.put(STAGE_ENROLLING, state.role)
                is SessionState.Active -> {
                    prefs.put(STAGE_ACTIVE, state.role)
                    prefs[FAMILY] = state.binding.familyId
                    prefs[PRINCIPAL] = state.binding.principalId
                    prefs[NAME] = state.binding.displayName
                }
            }
        }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.put(
        stage: String,
        role: Role,
    ) {
        this[STAGE] = stage
        this[ROLE] = role.name
    }

    private fun read(prefs: Preferences): SessionState {
        if (prefs[ENVIRONMENT] != environment) return SessionState.ChoosingRole
        val role = Role.entries.find { it.name == prefs[ROLE] } ?: return SessionState.ChoosingRole
        return when (prefs[STAGE]) {
            STAGE_ONBOARDING -> SessionState.Onboarding(role)
            STAGE_ENROLLING -> SessionState.Enrolling(role)
            STAGE_ACTIVE -> {
                val family = prefs[FAMILY] ?: return SessionState.ChoosingRole
                val principal = prefs[PRINCIPAL] ?: return SessionState.ChoosingRole
                SessionState.Active(role, DeviceBinding(family, principal, prefs[NAME].orEmpty()))
            }
            else -> SessionState.ChoosingRole
        }
    }

    private companion object {
        val ENVIRONMENT = stringPreferencesKey("environment")
        val STAGE = stringPreferencesKey("stage")
        val ROLE = stringPreferencesKey("role")
        val FAMILY = stringPreferencesKey("family_id")
        val PRINCIPAL = stringPreferencesKey("principal_id")
        val NAME = stringPreferencesKey("display_name")
        const val STAGE_ONBOARDING = "onboarding"
        const val STAGE_ENROLLING = "enrolling"
        const val STAGE_ACTIVE = "active"
    }
}
