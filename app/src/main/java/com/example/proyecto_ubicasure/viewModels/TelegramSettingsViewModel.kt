package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.parseTelegramLink
import com.example.proyecto_ubicasure.network.isTelegramAlreadyLinked
import com.example.proyecto_ubicasure.network.responseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class TelegramSettingsState(
    val creatingLink: Boolean = false,
    val linked: Boolean? = null,
    val linkPending: Boolean = false,
    val link: String? = null,
    val linkToOpen: String? = null,
    val error: String? = null
)

class TelegramSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(TelegramSettingsState())
    val state: StateFlow<TelegramSettingsState> = _state
    private var operation: Job? = null

    fun createLink() {
        if (operation?.isActive == true || _state.value.linked == true) return
        operation = viewModelScope.launch {
            _state.value = _state.value.copy(creatingLink = true, error = null)
            try {
                val response = StationBackend.api.createTelegramLink(prefs.getAuthorizationHeader())
                if (!response.isSuccessful) {
                    if (isTelegramAlreadyLinked(response.code(), response.errorBody()?.string())) {
                        _state.value = TelegramSettingsState(linked = true)
                        return@launch
                    }
                    error(responseError(response))
                }
                val link = parseTelegramLink(response.body())
                _state.value = TelegramSettingsState(linkPending = true, link = link, linkToOpen = link)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: "No se pudo generar el enlace de Telegram.")
            } finally {
                _state.value = _state.value.copy(creatingLink = false)
            }
        }
    }

    fun reopenLink() {
        if (operation?.isActive != true) _state.value = _state.value.copy(linkToOpen = _state.value.link, error = null)
    }

    fun onLinkOpened(error: String? = null) {
        // Abrir Telegram no demuestra que el usuario haya pulsado Iniciar.
        _state.value = _state.value.copy(linkToOpen = null, error = error)
    }
}
