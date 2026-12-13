package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.PushTestRequest
import com.example.proyecto_ubicasure.network.PushTestResponse
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.notifications.awaitTask
import com.google.firebase.messaging.FirebaseMessaging
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.IOException

data class PushDiagnosticsState(val testing: Boolean = false, val message: String? = null, val error: String? = null)

class PushDiagnosticsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(PushDiagnosticsState())
    val state: StateFlow<PushDiagnosticsState> = _state

    fun testNotification() {
        if (_state.value.testing) return
        _state.value = PushDiagnosticsState(testing = true)
        viewModelScope.launch {
            try {
                val token = withTimeout(30_000L) { FirebaseMessaging.getInstance().token.awaitTask() }
                val response = StationBackend.api.testPush(prefs.getAuthorizationHeader(), PushTestRequest(token))
                if (!response.isSuccessful) {
                    val detail = runCatching { Gson().fromJson(response.errorBody()?.string(), PushTestResponse::class.java) }.getOrNull()
                    error(detail?.error ?: "No se pudo enviar la prueba. Revisa tu conexión y el registro de avisos.")
                }
                _state.value = PushDiagnosticsState(message = response.body()?.message ?: "Firebase aceptó el aviso. Revisa las notificaciones del teléfono.")
            } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
                _state.value = PushDiagnosticsState(error = "Firebase tardó en responder. Vuelve a intentarlo.")
            } catch (error: CancellationException) { throw error }
            catch (_: IOException) { _state.value = PushDiagnosticsState(error = "No se pudo confirmar la prueba. Revisa la conexión y las notificaciones del teléfono.") }
            catch (error: Exception) { _state.value = PushDiagnosticsState(error = error.message ?: "No se pudo enviar el aviso de prueba.") }
        }
    }
}
