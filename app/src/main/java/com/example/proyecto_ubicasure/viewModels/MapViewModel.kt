package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Header
import com.example.proyecto_ubicasure.nav.messagesRoute

interface ChatApi {
    @POST("chats/")
    suspend fun createChat(@Header("Authorization") authorization: String, @Body body: ChatRequest): ChatResponse
}
data class ChatRequest(val sender: String, val stationId: Long)
data class ChatResponse(val id: String, val users: List<String>, val stationId: Long, val userName: String? = null)

class MapViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val chatApi = Retrofit.Builder().baseUrl(StationBackend.BASE_URL)
        .client(StationBackend.client)
        .addConverterFactory(GsonConverterFactory.create()).build().create(ChatApi::class.java)
    private val _alerts = MutableStateFlow<List<AlertCluster>>(emptyList())
    val alerts: StateFlow<List<AlertCluster>> = _alerts
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private var loadJob: Job? = null
    private var loadCenter: LatLng? = null
    private var loadGeneration = 0

    fun createChat(station: String, userEmail: String, navController: NavController, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (station.isBlank() || userEmail.isBlank()) { onError("No se pudo identificar el chat. Vuelve a iniciar sesión."); return }
        viewModelScope.launch {
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
                val chat = chatApi.createChat("Bearer ${session.token}", ChatRequest(userEmail, session.stationId))
                onSuccess()
                navController.navigate(messagesRoute(chat.id, chat.users.getOrNull(1) ?: station, userEmail, chat.userName.orEmpty())) {
                    launchSingleTop = true
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e.message ?: "No se pudo crear el chat.") }
        }
    }

    fun loadAlerts(currentLocation: LatLng?) {
        currentLocation ?: return
        if (loadJob?.isActive == true && currentLocation == loadCenter) return
        loadJob?.cancel()
        loadCenter = currentLocation
        val generation = ++loadGeneration
        loadJob = viewModelScope.launch {
            _loading.value = true
            _error.value = null
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
                val response = StationBackend.api.nearbyAlerts("Bearer ${session.token}", currentLocation.latitude, currentLocation.longitude, session.stationId)
                if (!response.isSuccessful) kotlin.error(responseError(response))
                val body = response.body() ?: kotlin.error("El servidor no devolvió las alertas.")
                _alerts.value = parseAlertClusters(body)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _error.value = e.message ?: "No se pudieron cargar las alertas." } finally { if (generation == loadGeneration) _loading.value = false }
        }
    }

    fun updateAttendance(alertId: String?, stations: List<String>) {
        if (alertId == null) return
        _alerts.value = _alerts.value.map { cluster ->
            cluster.copy(alerts = cluster.alerts.map { if (it.alertId == alertId) it.copy(attendingStations = stations) else it })
        }
    }
}
