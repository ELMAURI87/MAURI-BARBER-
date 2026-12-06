package com.mauridev.mauribarberpro.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.proPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mauri_barber_pro_prefs"
)

data class ProLocalPreferences(
    val dialCode: String = "+34",
    val backgroundGpsExplained: Boolean = false,
    val lastRadiusKm: Int = 12
)

class ProPreferencesStore(private val context: Context) {

    private object Keys {
        val DIAL_CODE = stringPreferencesKey("dial_code")
        val BG_GPS_EXPLAINED = booleanPreferencesKey("bg_gps_explained")
        val LAST_RADIUS_KM = intPreferencesKey("last_radius_km")
    }

    val preferencesFlow: Flow<ProLocalPreferences> = context.proPrefsDataStore.data.map { prefs ->
        ProLocalPreferences(
            dialCode = prefs[Keys.DIAL_CODE] ?: "+34",
            backgroundGpsExplained = prefs[Keys.BG_GPS_EXPLAINED] ?: false,
            lastRadiusKm = prefs[Keys.LAST_RADIUS_KM] ?: 12
        )
    }

    suspend fun saveDialCode(dialCode: String) {
        context.proPrefsDataStore.edit { it[Keys.DIAL_CODE] = dialCode }
    }

    suspend fun markBackgroundGpsExplained() {
        context.proPrefsDataStore.edit { it[Keys.BG_GPS_EXPLAINED] = true }
    }

    suspend fun saveLastRadiusKm(radiusKm: Int) {
        context.proPrefsDataStore.edit { it[Keys.LAST_RADIUS_KM] = radiusKm.coerceIn(1, 50) }
    }
}
