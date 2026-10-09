package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {
    private val _alertCount = MutableStateFlow<Int?>(null)
    val alertCount: StateFlow<Int?> = _alertCount
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _levelCounts = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val levelCounts: StateFlow<Map<Int, Int>> = _levelCounts
    private var loadJob: Job? = null

    fun loadNearbyAlerts(currentLocation: LatLng?) {
        currentLocation ?: return
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _error.value = null
            try {
                val response = StationBackend.api.nearbyAlerts(currentLocation.latitude, currentLocation.longitude)
                if (!response.isSuccessful) kotlin.error(responseError(response))
                val body = response.body() ?: kotlin.error("El servidor no devolvió las alertas.")
                val alerts = parseAlertClusters(body).flatMap { it.alerts }
                _alertCount.value = alerts.size
                _levelCounts.value = alerts.mapNotNull { it.level }.groupingBy { it }.eachCount()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _error.value = e.message ?: "No se pudieron cargar las alertas." }
        }
    }
}
