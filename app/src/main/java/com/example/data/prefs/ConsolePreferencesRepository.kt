package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PlatformTrack
import com.example.data.model.ThemeMode
import com.example.data.model.enumValueOrDefault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.consoleDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fairchild_trustagent_prefs"
)

data class ConsolePreferences(
    val themeMode: ThemeMode = ThemeMode.OBSIDIAN_GOLD,
    val offlineMockMode: Boolean = false,
    val strictModeratedAiInit: Boolean = true,
    val defaultPlatformFilter: PlatformTrack? = null,
    val sentinelHighContrast: Boolean = false,
    val sentinelLargeText: Boolean = false,
    val sentinelReducedMotion: Boolean = false,
    val sentinelSpokenAlerts: Boolean = true,
    val geofenceZoneName: String = "Fairchild HQ Pentagon",
    val geofenceLat: Double = 37.4220,
    val geofenceLon: Double = -122.0841,
    val geofenceRadiusMeters: Float = 250f,
    val geofenceProjectedOnRadar: Boolean = true,
    val geofencePolygonId: String = "fairchild_hq_pentagon",
    val geofenceAdminRestrictionEnabled: Boolean = true,
    val biometricGateEnabled: Boolean = true
)

class ConsolePreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.consoleDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OFFLINE_MOCK_MODE = booleanPreferencesKey("offline_mock_mode")
        val STRICT_MODERATED_AI_INIT = booleanPreferencesKey("strict_moderated_ai_init")
        val DEFAULT_PLATFORM_FILTER = stringPreferencesKey("default_platform_filter")
        val SENTINEL_HIGH_CONTRAST = booleanPreferencesKey("sentinel_high_contrast")
        val SENTINEL_LARGE_TEXT = booleanPreferencesKey("sentinel_large_text")
        val SENTINEL_REDUCED_MOTION = booleanPreferencesKey("sentinel_reduced_motion")
        val SENTINEL_SPOKEN_ALERTS = booleanPreferencesKey("sentinel_spoken_alerts")
        val GEOFENCE_NAME = stringPreferencesKey("geofence_zone_name")
        val GEOFENCE_LAT = doublePreferencesKey("geofence_lat")
        val GEOFENCE_LON = doublePreferencesKey("geofence_lon")
        val GEOFENCE_RADIUS_M = floatPreferencesKey("geofence_radius_m")
        val GEOFENCE_PROJECTED = booleanPreferencesKey("geofence_projected")
        val GEOFENCE_POLYGON_ID = stringPreferencesKey("geofence_polygon_id")
        val GEOFENCE_ADMIN_RESTRICTION = booleanPreferencesKey("geofence_admin_restriction")
        val BIOMETRIC_GATE_ENABLED = booleanPreferencesKey("biometric_gate_enabled")
    }

    val preferencesFlow: Flow<ConsolePreferences> = dataStore.data.map { prefs ->
        val trackRaw = prefs[Keys.DEFAULT_PLATFORM_FILTER]
        ConsolePreferences(
            themeMode = enumValueOrDefault(prefs[Keys.THEME_MODE], ThemeMode.OBSIDIAN_GOLD),
            offlineMockMode = prefs[Keys.OFFLINE_MOCK_MODE] ?: false,
            strictModeratedAiInit = prefs[Keys.STRICT_MODERATED_AI_INIT] ?: true,
            defaultPlatformFilter = if (trackRaw.isNullOrBlank()) null else enumValueOrDefault(trackRaw, PlatformTrack.ANDROID),
            sentinelHighContrast = prefs[Keys.SENTINEL_HIGH_CONTRAST] ?: false,
            sentinelLargeText = prefs[Keys.SENTINEL_LARGE_TEXT] ?: false,
            sentinelReducedMotion = prefs[Keys.SENTINEL_REDUCED_MOTION] ?: false,
            sentinelSpokenAlerts = prefs[Keys.SENTINEL_SPOKEN_ALERTS] ?: true,
            geofenceZoneName = prefs[Keys.GEOFENCE_NAME] ?: "Fairchild HQ Pentagon",
            geofenceLat = prefs[Keys.GEOFENCE_LAT] ?: 37.4220,
            geofenceLon = prefs[Keys.GEOFENCE_LON] ?: -122.0841,
            geofenceRadiusMeters = prefs[Keys.GEOFENCE_RADIUS_M] ?: 250f,
            geofenceProjectedOnRadar = prefs[Keys.GEOFENCE_PROJECTED] ?: true,
            geofencePolygonId = prefs[Keys.GEOFENCE_POLYGON_ID] ?: "fairchild_hq_pentagon",
            geofenceAdminRestrictionEnabled = prefs[Keys.GEOFENCE_ADMIN_RESTRICTION] ?: true,
            biometricGateEnabled = prefs[Keys.BIOMETRIC_GATE_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOfflineMockMode(enabled: Boolean) {
        dataStore.edit { it[Keys.OFFLINE_MOCK_MODE] = enabled }
    }

    suspend fun setStrictModeratedAiInit(strict: Boolean) {
        dataStore.edit { it[Keys.STRICT_MODERATED_AI_INIT] = strict }
    }

    suspend fun setDefaultPlatformFilter(track: PlatformTrack?) {
        dataStore.edit { prefs ->
            if (track == null) prefs.remove(Keys.DEFAULT_PLATFORM_FILTER)
            else prefs[Keys.DEFAULT_PLATFORM_FILTER] = track.name
        }
    }

    suspend fun setSentinelHighContrast(enabled: Boolean) {
        dataStore.edit { it[Keys.SENTINEL_HIGH_CONTRAST] = enabled }
    }

    suspend fun setSentinelLargeText(enabled: Boolean) {
        dataStore.edit { it[Keys.SENTINEL_LARGE_TEXT] = enabled }
    }

    suspend fun setSentinelReducedMotion(enabled: Boolean) {
        dataStore.edit { it[Keys.SENTINEL_REDUCED_MOTION] = enabled }
    }

    suspend fun setSentinelSpokenAlerts(enabled: Boolean) {
        dataStore.edit { it[Keys.SENTINEL_SPOKEN_ALERTS] = enabled }
    }

    suspend fun updateGeofenceZone(
        name: String,
        lat: Double,
        lon: Double,
        radiusMeters: Float,
        projectedOnRadar: Boolean
    ) {
        dataStore.edit {
            it[Keys.GEOFENCE_NAME] = name.trim().ifBlank { "Fairchild HQ Pentagon" }
            it[Keys.GEOFENCE_LAT] = lat.coerceIn(-90.0, 90.0)
            it[Keys.GEOFENCE_LON] = lon.coerceIn(-180.0, 180.0)
            it[Keys.GEOFENCE_RADIUS_M] = radiusMeters.coerceIn(50f, 5000f)
            it[Keys.GEOFENCE_PROJECTED] = projectedOnRadar
        }
    }

    suspend fun setGeofencePolygonId(polygonId: String) {
        dataStore.edit { it[Keys.GEOFENCE_POLYGON_ID] = polygonId }
    }

    suspend fun setGeofenceAdminRestrictionEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GEOFENCE_ADMIN_RESTRICTION] = enabled }
    }

    suspend fun setBiometricGateEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_GATE_ENABLED] = enabled }
    }
}
