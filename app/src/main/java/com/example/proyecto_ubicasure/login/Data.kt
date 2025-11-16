package com.example.proyecto_ubicasure.login

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

class UserPreferences(private val context: Context) {

    companion object {
        val EMAIL_KEY = stringPreferencesKey("email")
        val STATION_KEY = stringPreferencesKey("station")
        val POSITION_KEY = stringPreferencesKey("position")
        val CODE_KEY = stringPreferencesKey("code")
    }

    val email: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[EMAIL_KEY] ?: "No user"
    }

    val station: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[STATION_KEY] ?: ""
    }

    val position: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[POSITION_KEY] ?: ""
    }

    val code: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[CODE_KEY] ?: ""
    }

    suspend fun saveUser(email: String, station: String, position: String, code: String) {
        context.dataStore.edit { prefs ->
            prefs[EMAIL_KEY] = email
            prefs[STATION_KEY] = station
            prefs[POSITION_KEY] = position
            prefs[CODE_KEY] = code
        }
    }

    suspend fun clearUser() {
        context.dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}