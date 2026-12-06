package com.example.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.ServiceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mauriBarberPrefs: DataStore<Preferences> by preferencesDataStore(
    name = "mauri_barber_client_prefs"
)

data class PersistedClientPrefs(
    val permissionsPromptCompleted: Boolean = false,
    val lastServiceMode: ServiceMode = ServiceMode.HOME,
    val lastDialCode: String = "+34",
    val lastAddressLabel: String = "",
    val lastLat: Double? = null,
    val lastLng: Double? = null
)

class ClientPreferencesStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.mauriBarberPrefs)

    val preferencesFlow: Flow<PersistedClientPrefs> = dataStore.data.map { prefs ->
        PersistedClientPrefs(
            permissionsPromptCompleted = prefs[KEY_PERMISSIONS_COMPLETED] ?: false,
            lastServiceMode = ServiceMode.fromRaw(prefs[KEY_LAST_MODE]),
            lastDialCode = prefs[KEY_LAST_DIAL_CODE] ?: "+34",
            lastAddressLabel = prefs[KEY_LAST_ADDRESS_LABEL] ?: "",
            lastLat = prefs[KEY_LAST_LAT],
            lastLng = prefs[KEY_LAST_LNG]
        )
    }

    suspend fun markPermissionsPromptCompleted() {
        dataStore.edit { it[KEY_PERMISSIONS_COMPLETED] = true }
    }

    suspend fun setLastServiceMode(mode: ServiceMode) {
        dataStore.edit { it[KEY_LAST_MODE] = mode.name }
    }

    suspend fun setLastDialCode(dialCode: String) {
        dataStore.edit { it[KEY_LAST_DIAL_CODE] = dialCode }
    }

    suspend fun saveLastSelectedLocation(label: String, lat: Double, lng: Double) {
        dataStore.edit {
            it[KEY_LAST_ADDRESS_LABEL] = label
            it[KEY_LAST_LAT] = lat
            it[KEY_LAST_LNG] = lng
        }
    }

    private companion object {
        val KEY_PERMISSIONS_COMPLETED = booleanPreferencesKey("permissions_prompt_completed")
        val KEY_LAST_MODE = stringPreferencesKey("last_service_mode")
        val KEY_LAST_DIAL_CODE = stringPreferencesKey("last_dial_code")
        val KEY_LAST_ADDRESS_LABEL = stringPreferencesKey("last_address_label")
        val KEY_LAST_LAT = doublePreferencesKey("last_lat")
        val KEY_LAST_LNG = doublePreferencesKey("last_lng")
    }
}
