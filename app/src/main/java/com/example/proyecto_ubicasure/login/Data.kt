package com.example.proyecto_ubicasure.login

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.example.proyecto_ubicasure.tracking.LocationSharingManager

private val Context.dataStore by preferencesDataStore(name = "user_prefs")


class UserPreferences(private val context: Context) {

    companion object {
        val EMAIL_KEY = stringPreferencesKey("email")
        val STATION_KEY = stringPreferencesKey("station")
        val STATION_ID_KEY = longPreferencesKey("stationId")
        val POSITION_KEY = stringPreferencesKey("position")
        val CODE_KEY = stringPreferencesKey("code")
        val FULL_NAME_KEY = stringPreferencesKey("fullName")
        val TOKEN_KEY = stringPreferencesKey("token")
        val PHONE_KEY = stringPreferencesKey("phone")
    }

    val email: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[EMAIL_KEY] ?: "No user"
    }

    val fullName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[FULL_NAME_KEY] ?: ""
    }

    val station: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[STATION_KEY] ?: ""
    }

    val position: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[POSITION_KEY] ?: ""
    }

    val stationId: Flow<Long> = context.dataStore.data.map { it[STATION_ID_KEY] ?: 0L }

    val code: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[CODE_KEY] ?: ""
    }

    val token: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[TOKEN_KEY] ?: ""
    }

    val phone: Flow<String> = context.dataStore.data.map { it[PHONE_KEY] ?: "" }

    val session: Flow<StationSession> = context.dataStore.data.map {
        StationSession(it[EMAIL_KEY] ?: "", it[TOKEN_KEY] ?: "", it[STATION_KEY] ?: "", it[FULL_NAME_KEY] ?: "",
            it[STATION_ID_KEY] ?: 0L, it[POSITION_KEY] ?: "")
    }

    suspend fun getAuthorizationHeader(): String {
        val current = session.first()
        check(current.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
        return "Bearer ${current.token}"
    }

    suspend fun saveUser(
        email: String,
        fullName: String,
        station: String,
        stationId: Long,
        position: String,
        code: String,
        token: String,
        phone: String = ""
    ) {
        require(stationId in 1L..4_294_967_295L) { "La estación recibida no es válida." }
        context.dataStore.edit { prefs ->
            prefs[EMAIL_KEY] = email
            prefs[STATION_KEY] = station
            prefs[STATION_ID_KEY] = stationId
            prefs[POSITION_KEY] = position
            prefs[CODE_KEY] = code
            prefs[FULL_NAME_KEY] = fullName
            prefs[TOKEN_KEY] = token
            prefs[PHONE_KEY] = phone
        }
    }

    suspend fun savePosition(position: String) {
        context.dataStore.edit { it[POSITION_KEY] = position }
    }

    suspend fun saveContact(fullName: String, phone: String) {
        context.dataStore.edit {
            it[FULL_NAME_KEY] = fullName
            it[PHONE_KEY] = phone
        }
    }

    suspend fun clearUser() {
        LocationSharingManager.stop(context.applicationContext)
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    suspend fun clearUserIfToken(expectedToken: String) {
        var cleared = false
        context.dataStore.edit { prefs ->
            if (prefs[TOKEN_KEY] == expectedToken) {
                prefs.clear()
                cleared = true
            }
        }
        if (cleared) LocationSharingManager.stop(context.applicationContext)
    }
}
