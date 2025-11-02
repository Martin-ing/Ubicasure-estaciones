package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

interface ChatApi {
    @POST("chats/")
    suspend fun createChat(@Body body: ChatRequest): ChatResponse
}

data class ChatRequest(
    val sender: String,
    val receiver: String
)

data class ChatResponse(
    val users: List<String>
)

class MapViewModel : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val chatApi = retrofit.create(ChatApi::class.java)

    fun createChat(sender: String, receiver: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                chatApi.createChat(ChatRequest(sender, receiver))
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Error al crear chat")
            }
        }
    }

    private val alertsApi = retrofit.create(AlertsApi::class.java)

    private val _alerts = MutableStateFlow<List<Alert>>(emptyList())
    val alerts: StateFlow<List<Alert>> = _alerts

    fun loadAlerts(currentLocation: LatLng?) {
        currentLocation ?: return
        viewModelScope.launch {
            try {
                val response = alertsApi.getNearbyAlerts(currentLocation.latitude, currentLocation.longitude)
                if (response.isSuccessful) {
                    _alerts.value = response.body() ?: emptyList()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}