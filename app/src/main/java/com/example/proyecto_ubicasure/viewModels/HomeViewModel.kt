package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.example.proyecto_ubicasure.login.UserPreferences

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _alertCount = MutableStateFlow<Int?>(null)
    val alertCount: StateFlow<Int?> = _alertCount
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _levelCounts = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val levelCounts: StateFlow<Map<Int, Int>> = _levelCounts
    private var loadJob: Job? = null
    private var profileJob: Job? = null

    fun refreshProfile() {
        if (profileJob?.isActive == true) return
        profileJob = viewModelScope.launch {
            try {
                val session = prefs.session.first()
                if (!session.isSignedIn) return@launch
                val response = StationBackend.api.sessionMembers("Bearer ${session.token}", session.stationId)
                if (response.isSuccessful) response.body()?.firstOrNull { it.email == session.email }?.let { prefs.savePosition(it.position) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Un fallo temporal no elimina la sesión. */ }
        }
    }

    fun loadNearbyAlerts(currentLocation: LatLng?) {
        currentLocation ?: return
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _error.value = null
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
                val response = StationBackend.api.nearbyAlerts("Bearer ${session.token}", currentLocation.latitude, currentLocation.longitude, session.stationId)
                if (!response.isSuccessful) kotlin.error(responseError(response))
                val body = response.body() ?: kotlin.error("El servidor no devolvió las alertas.")
                val alerts = parseAlertClusters(body).flatMap { it.alerts }
                _alertCount.value = alerts.size
                _levelCounts.value = alerts.mapNotNull { it.level }.groupingBy { it }.eachCount()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _error.value = e.message ?: "No se pudieron cargar las alertas." }
        }
    }
}
