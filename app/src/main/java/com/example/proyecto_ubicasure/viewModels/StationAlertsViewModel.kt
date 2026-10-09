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

data class StationAlertsState(val loading: Boolean = false, val alerts: List<Alert> = emptyList(), val error: String? = null)

class StationAlertsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(StationAlertsState())
    val state: StateFlow<StationAlertsState> = _state
    private var loadingJob: Job? = null

    fun load() {
        if (loadingJob?.isActive == true) return
        loadingJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val session = prefs.session.first()
                check(session.isSignedIn && session.station.isNotBlank()) { "Vuelve a iniciar sesión para consultar tu estación." }
                val response = StationBackend.api.stationAlerts("Bearer ${session.token}", session.station)
                if (!response.isSuccessful) error(responseError(response))
                val body = response.body() ?: error("El servidor no devolvió las alertas.")
                _state.value = StationAlertsState(alerts = parseAlertClusters(body).flatMap { it.alerts })
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = _state.value.copy(error = e.message ?: "No se pudieron obtener las alertas.") } finally { _state.value = _state.value.copy(loading = false) }
        }
    }
}
