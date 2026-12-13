package com.example.proyecto_ubicasure.viewModels

import com.example.proyecto_ubicasure.network.StationBackend
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

data class Report(
    val reportId: Int,
    val stationName: String,
    val stationId: Long,
    val memberEmail: String,
    val userEmail: String,
    val content: String,
    val createdAt: String,
    val combinedId: Long? = null,
    val alertCount: Int = 0,
    val userCount: Int = 0
)

interface ReportsApi {
    @GET("getByStation")
    suspend fun getReportsByStation(
        @Header("Authorization") authorization: String
    ): List<Report>
}

class ReportsViewModelFactory(
    private val userPrefs: UserPreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReportsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ReportsViewModel(userPrefs) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

class ReportsViewModel(private val userPrefs: UserPreferences) : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .client(StationBackend.client)
        .baseUrl(StationBackend.BASE_URL + "reports/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(ReportsApi::class.java)

    private val _reports = MutableStateFlow<List<Report>>(emptyList())
    val reports: StateFlow<List<Report>> = _reports

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun fetchReports() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val authorization = userPrefs.getAuthorizationHeader()

                val response = api.getReportsByStation(
                    authorization = authorization
                )

                _reports.value = response
                _error.value = null
            } catch (e: HttpException) {
                _error.value = when (e.code()) {
                    401 -> "La sesión ha expirado o el token no es válido."
                    403 -> "No tienes permiso para consultar los reportes."
                    else -> "Error al obtener los reportes: ${e.message()}"
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _error.value = "Error al obtener los reportes: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
