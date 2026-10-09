package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.AnalyzeImageRequest
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class AlertActionsState(
    val attending: Boolean = false,
    val analyzingUrl: String? = null,
    val manualAnalysis: Map<String, IncidentAnalysis> = emptyMap(),
    val error: String? = null,
    val notice: String? = null
)

class AlertActionsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(AlertActionsState())
    val state: StateFlow<AlertActionsState> = _state
    private var operation: Job? = null

    fun clear() {
        operation?.cancel()
        _state.value = AlertActionsState()
    }

    fun attend(alert: Alert, onUpdated: (List<String>) -> Unit) {
        if (_state.value.attending || _state.value.analyzingUrl != null) return
        val id = alert.alertId ?: return
        operation = viewModelScope.launch {
            _state.value = _state.value.copy(attending = true, error = null, notice = null)
            try {
                val response = StationBackend.api.attendAlert(prefs.getAuthorizationHeader(), id)
                if (!response.isSuccessful) error(responseError(response))
                val body = response.body() ?: error("El servidor no confirmó la atención.")
                val stations = parseAttendingStations(body)
                check(prefs.station.first() in stations) { "El servidor no confirmó que tu estación esté atendiendo la alerta." }
                onUpdated(stations)
                _state.value = _state.value.copy(notice = "Tu estación está atendiendo esta alerta.")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = _state.value.copy(error = e.message ?: "No se pudo atender la alerta.") } finally { _state.value = _state.value.copy(attending = false) }
        }
    }

    fun analyze(imageUrl: String) {
        if (_state.value.attending || _state.value.analyzingUrl != null) return
        operation = viewModelScope.launch {
            _state.value = _state.value.copy(analyzingUrl = imageUrl, error = null, notice = null)
            try {
                val response = StationBackend.api.analyzeImage(prefs.getAuthorizationHeader(), AnalyzeImageRequest(imageUrl))
                if (!response.isSuccessful) error(responseError(response))
                val result = parseIncidentAnalysis(response.body())
                _state.value = _state.value.copy(manualAnalysis = _state.value.manualAnalysis + (imageUrl to result))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = _state.value.copy(error = e.message ?: "No se pudo analizar la imagen.") } finally { _state.value = _state.value.copy(analyzingUrl = null) }
        }
    }
}
