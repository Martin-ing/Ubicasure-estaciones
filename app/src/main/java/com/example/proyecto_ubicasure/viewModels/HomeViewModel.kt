package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query


data class Alert(
    val email: String,
    val latitude: Double,
    val longitude: Double
)

interface AlertsApi {
    @GET("alerts")
    suspend fun getNearbyAlerts(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double
    ): Response<List<Alert>>
}

class HomeViewModel : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val alertsApi = retrofit.create(AlertsApi::class.java)

    private val _alertCount = MutableStateFlow<Int?>(null)
    val alertCount: StateFlow<Int?> = _alertCount

    fun loadNearbyAlerts(currentLocation: LatLng?) {
        currentLocation ?: return
        viewModelScope.launch {
            try {
                val response = alertsApi.getNearbyAlerts(currentLocation.latitude, currentLocation.longitude)
                if (response.isSuccessful) {
                    _alertCount.value = response.body()?.size ?: 0
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}