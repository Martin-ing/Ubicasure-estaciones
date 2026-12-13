package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class SavedAlertAnalysisState(
    val imageIndex: Int,
    val loading: Boolean = false,
    val result: ImageAnalysisResult? = null,
    val error: String? = null
)

data class AlertActionsState(
    val attending: Boolean = false,
    val analysis: SavedAlertAnalysisState? = null,
    val error: String? = null,
    val notice: String? = null
)

class AlertActionsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(AlertActionsState())
    val state: StateFlow<AlertActionsState> = _state
    private var operation: Job? = null
    private var analysisRequest: Job? = null

    fun clear() {
        operation?.cancel()
        analysisRequest?.cancel()
        _state.value = AlertActionsState()
    }

    fun attend(alert: Alert, onUpdated: (List<String>) -> Unit) {
        if (_state.value.attending || _state.value.analysis?.loading == true) return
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

    fun closeAnalysis() {
        analysisRequest?.cancel()
        _state.value = _state.value.copy(analysis = null)
    }

    fun viewAnalysis(alert: Alert, imageIndex: Int) {
        if (_state.value.attending) return
        val imageUrl = alert.images.getOrNull(imageIndex) ?: return
        analysisRequest?.cancel()
        val cached = alert.analysis.getOrNull(imageIndex)?.takeIf { it.hasResult }
        val displayed = SavedAlertAnalysisState(imageIndex, loading = cached == null, result = cached)
        _state.value = _state.value.copy(analysis = displayed)
        if (cached != null) return
        val alertId = alert.alertId
        if (alertId == null) {
            _state.value = _state.value.copy(analysis = displayed.copy(loading = false))
            return
        }
        analysisRequest = viewModelScope.launch {
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para consultar el análisis." }
                // La lista de la estación no incluye analysis. GET /alerts sí devuelve el resultado guardado.
                val response = StationBackend.api.nearbyAlerts("Bearer ${session.token}",
                    alert.latitude, alert.longitude, session.stationId)
                if (!response.isSuccessful) error(responseError(response))
                val body = response.body() ?: error("No se pudo consultar el análisis guardado.")
                val stored = parseAlertClusters(body).flatMap { it.alerts }.firstOrNull { it.alertId == alertId }
                val storedIndex = stored?.images?.indexOf(imageUrl) ?: -1
                val result = stored?.analysis?.getOrNull(storedIndex)?.takeIf { it.hasResult }
                    ?.copy(imageNumber = imageIndex + 1, imageUrl = imageUrl)
                _state.value = _state.value.copy(analysis = displayed.copy(loading = false, result = result))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(analysis = displayed.copy(loading = false,
                    error = e.message ?: "No se pudo consultar el análisis guardado."))
            }
        }
    }
}
