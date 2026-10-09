package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

interface ChatApi {
    @POST("chats/")
    suspend fun createChat(@Body body: ChatRequest): ChatResponse
}
data class ChatRequest(val sender: String, val receiver: String)
data class ChatResponse(val users: List<String>)

class MapViewModel : ViewModel() {
    private val client = OkHttpClient()
    private val chatApi = Retrofit.Builder().baseUrl(StationBackend.BASE_URL)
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

    fun createChat(sender: String, receiver: String, navController: NavController, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (sender.isBlank()) { onError("No se pudo identificar tu estación. Vuelve a iniciar sesión."); return }
        viewModelScope.launch {
            try {
                if (!getChatIfExists(sender, receiver)) chatApi.createChat(ChatRequest(sender, receiver))
                onSuccess()
                navController.navigate("chat")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { onError(e.message ?: "No se pudo crear el chat.") }
        }
    }

    suspend fun getChatIfExists(user1: String, user2: String): Boolean = withContext(Dispatchers.IO) {
        val url = StationBackend.BASE_URL.toHttpUrl().newBuilder()
            .addPathSegments("chats/getByBothUsers").addPathSegment(user1).addPathSegment(user2).build()
        client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
            when (response.code) {
                200 -> true
                404 -> false
                else -> kotlin.error("No se pudo consultar el chat (${response.code}).")
            }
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
                val response = StationBackend.api.nearbyAlerts(currentLocation.latitude, currentLocation.longitude)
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
