package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class ReportAlertDetail(val alertId: String, val userEmail: String, val userName: String? = null,
    val createdAt: String? = null, val images: List<String> = emptyList(), val chatId: String? = null,
    val chatLookupUnavailable: Boolean = false)
data class ReportDetails(val reportId: Int, val combinedId: Long? = null, val alerts: List<ReportAlertDetail> = emptyList(),
    val alertCount: Int = 0, val userCount: Int = 0, val legacyUnlinked: Boolean = false,
    val chatId: String? = null, val chatLookupUnavailable: Boolean = false)
data class ReportConversation(val chatId: String, val userEmail: String, val userName: String? = null,
    val station: String, val anchorAt: String? = null, val anchorSource: String = "report")
data class ReportConversationRequest(val alertId: String? = null)

interface ReportDetailsApi {
    @GET("reports/{reportId}/details")
    suspend fun details(@Header("Authorization") authorization: String, @Path("reportId") reportId: Int): ReportDetails
    @POST("reports/{reportId}/conversation")
    suspend fun conversation(@Header("Authorization") authorization: String, @Path("reportId") reportId: Int,
        @Body body: ReportConversationRequest): ReportConversation
}

data class ReportDetailsState(val reportId: Int? = null, val loading: Boolean = false, val busy: Boolean = false,
    val details: ReportDetails? = null, val error: String? = null, val openingAlertId: String? = null)

class ReportDetailsViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val api = Retrofit.Builder().baseUrl(StationBackend.BASE_URL)
        .client(StationBackend.client.newBuilder().retryOnConnectionFailure(false).build())
        .addConverterFactory(GsonConverterFactory.create()).build().create(ReportDetailsApi::class.java)
    private val _state = MutableStateFlow(ReportDetailsState())
    val state: StateFlow<ReportDetailsState> = _state
    private var generation = 0
    private var request: Job? = null

    fun clear() {
        generation++
        request?.cancel()
        _state.value = ReportDetailsState()
    }
    private fun current(id: Int, version: Int) = generation == version && _state.value.reportId == id
    private fun message(error: Exception): String = when ((error as? HttpException)?.code()) {
        401 -> "Vuelve a iniciar sesión para consultar el reporte."
        403 -> "Tu estación no tiene permiso para consultar esta alerta o conversación."
        404 -> "No se encontró el reporte o su conversación. Actualiza la lista."
        409 -> "El incidente cambió. Vuelve a abrir los detalles del reporte."
        else -> "No se pudo completar la consulta. Revisa tu conexión e intenta de nuevo."
    }

    fun load(report: Report) {
        clear()
        val version = generation
        _state.value = ReportDetailsState(reportId = report.reportId, loading = true)
        request = viewModelScope.launch {
            try {
                val value = api.details(prefs.getAuthorizationHeader(), report.reportId)
                if (current(report.reportId, version)) _state.value = _state.value.copy(details = value, loading = false)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { if (current(report.reportId, version)) _state.value = _state.value.copy(loading = false, error = message(error)) }
        }
    }

    fun openConversation(report: Report, alert: ReportAlertDetail?, onSuccess: (ReportConversation) -> Unit) {
        if (_state.value.busy) return
        val version = generation
        _state.value = _state.value.copy(busy = true, openingAlertId = alert?.alertId, error = null)
        request = viewModelScope.launch {
            try {
                val value = api.conversation(prefs.getAuthorizationHeader(), report.reportId, ReportConversationRequest(alert?.alertId))
                if (current(report.reportId, version)) {
                    _state.value = _state.value.copy(busy = false, openingAlertId = null)
                    onSuccess(value)
                }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if (current(report.reportId, version)) _state.value = _state.value.copy(busy = false, openingAlertId = null, error = message(error))
            }
        }
    }
    override fun onCleared() { clear(); super.onCleared() }
}
