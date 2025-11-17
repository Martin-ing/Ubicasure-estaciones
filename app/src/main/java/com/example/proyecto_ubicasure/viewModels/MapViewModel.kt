package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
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
    private val client = okhttp3.OkHttpClient()

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val chatApi = retrofit.create(ChatApi::class.java)

    fun createChat(
        sender: String,
        receiver: String,
        navController: NavController,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val exists = getChatIfExists(sender, receiver)

                if (!exists) {
                    chatApi.createChat(ChatRequest(sender, receiver))
                    onSuccess()
                }

            } catch (e: Exception) {
                onError(e.message ?: "Error al crear chat")
            }
            navController.navigate("chat")
        }
    }

    suspend fun getChatIfExists(user1: String, user2: String): Boolean {
        return withContext(Dispatchers.IO) {
            val url =
                "https://ubicasure-back-402661808663.us-central1.run.app/chats/getByBothUsers/$user1/$user2"

            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            val response = client.newCall(request).execute()
            return@withContext when (response.code) {
                200 -> true
                404 -> false
                else -> false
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