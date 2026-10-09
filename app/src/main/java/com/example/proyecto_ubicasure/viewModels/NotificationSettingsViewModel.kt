package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.UpdateContactRequest
import com.example.proyecto_ubicasure.network.normalizeGuatemalaPhone
import com.example.proyecto_ubicasure.network.responseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class NotificationSettingsState(val saving: Boolean = false, val error: String? = null, val saved: Boolean = false)

class NotificationSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(NotificationSettingsState())
    val state: StateFlow<NotificationSettingsState> = _state
    fun savePhone(phone: String) {
        if (_state.value.saving) return
        val normalized = normalizeGuatemalaPhone(phone)
        if (normalized == null) { _state.value = NotificationSettingsState(error = "Ingresa un teléfono de Guatemala de 8 dígitos, con +502 opcional."); return }
        viewModelScope.launch {
            _state.value = NotificationSettingsState(saving = true)
            try {
                val session = prefs.session.first()
                check(session.isSignedIn && session.fullName.isNotBlank()) { "Vuelve a iniciar sesión para actualizar tus datos." }
                val response = StationBackend.api.updateContact("Bearer ${session.token}", session.email, UpdateContactRequest(session.fullName, normalized))
                if (!response.isSuccessful) error(responseError(response))
                prefs.saveContact(session.fullName, normalized)
                _state.value = NotificationSettingsState(saved = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = NotificationSettingsState(error = e.message ?: "No se pudo guardar el teléfono.") }
        }
    }
}
