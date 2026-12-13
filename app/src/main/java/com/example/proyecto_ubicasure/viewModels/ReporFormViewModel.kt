package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.network.responseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

data class ReportCandidate(
    val alertId: String = "",
    val userEmail: String = "",
    val userName: String? = null,
    val hasImages: Boolean = false,
    val createdAt: String? = null,
    val reliability: Int? = null,
    val combinedId: Long? = null,
    val alertCount: Int = 1,
    val userCount: Int = 1,
    val alerts: List<ReportCandidateAlert> = emptyList()
) {
    val selectionKey: String get() = combinedId?.let { "group:$it" } ?: "alert:$alertId"
    val entries: List<ReportCandidateAlert> get() = alerts.ifEmpty {
        listOf(ReportCandidateAlert(alertId, userEmail, userName, hasImages, createdAt, reliability))
    }
}

data class ReportCandidateAlert(val alertId: String = "", val userEmail: String = "", val userName: String? = null,
    val hasImages: Boolean = false, val createdAt: String? = null, val reliability: Int? = null)

data class ReportRequest(val combinedId: Long? = null, val alertId: String? = null, val content: String, val isTruthful: Boolean)
data class ReportReliabilityUpdate(val userEmail: String = "", val hasImages: Boolean = false,
    val before: Int = 0, val after: Int = 0, val change: Int = 0)

data class ReportResponse(
    val message: String? = null,
    val reportId: Int? = null,
    val reliabilityAfter: Int? = null,
    val combinedId: Long? = null,
    val userCount: Int = 0,
    val alertCount: Int = 0,
    val reliabilityUpdates: List<ReportReliabilityUpdate> = emptyList()
)

interface ReportsApiget {
    @GET("reports/candidates")
    suspend fun candidates(@Header("Authorization") authorization: String): Response<List<ReportCandidate>>

    @POST("reports/")
    suspend fun createReport(@Header("Authorization") authorization: String,
        @Body body: ReportRequest): Response<ReportResponse>
}

data class ReportFormState(
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    val loadingCandidates: Boolean = false,
    val candidates: List<ReportCandidate> = emptyList(),
    val candidatesError: String? = null
)

class ReportFormViewModel(private val userPrefs: UserPreferences) : ViewModel() {
    private val api = Retrofit.Builder().client(StationBackend.client.newBuilder().retryOnConnectionFailure(false).build())
        .baseUrl(StationBackend.BASE_URL).addConverterFactory(GsonConverterFactory.create()).build()
        .create(ReportsApiget::class.java)
    private val _state = MutableStateFlow(ReportFormState())
    val state: StateFlow<ReportFormState> = _state
    private var candidatesRequest: Job? = null

    fun loadCandidates() {
        if (candidatesRequest?.isActive == true || _state.value.isLoading) return
        _state.value = _state.value.copy(loadingCandidates = true, candidatesError = null)
        candidatesRequest = viewModelScope.launch {
            try {
                val response = api.candidates(userPrefs.getAuthorizationHeader())
                if (!response.isSuccessful) error(responseError(response))
                _state.value = _state.value.copy(candidates = response.body().orEmpty())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = _state.value.copy(candidatesError = error.message ?: "No se pudieron consultar las alertas.")
            } finally {
                _state.value = _state.value.copy(loadingCandidates = false)
            }
        }
    }

    fun sendReport(candidate: ReportCandidate, content: String, isTruthful: Boolean) {
        if (_state.value.isLoading || _state.value.successMessage != null) return
        if ((candidate.combinedId == null && candidate.alertId.isBlank()) || content.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Selecciona un incidente y escribe el reporte.")
            return
        }
        _state.value = _state.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            var refreshSelection = false
            try {
                val response = api.createReport(userPrefs.getAuthorizationHeader(),
                    ReportRequest(combinedId = candidate.combinedId,
                        alertId = candidate.alertId.takeIf { candidate.combinedId == null }, content = content.trim(), isTruthful = isTruthful))
                if (response.code() >= 500) error("No se pudo confirmar el guardado. Revisa la lista de reportes antes de volver a enviarlo.")
                refreshSelection = response.code() == 409
                if (!response.isSuccessful) error(responseError(response))
                val result = response.body() ?: error("No se recibió la confirmación. Revisa la lista de reportes antes de volver a enviar.")
                val people = result.userCount.takeIf { it > 0 } ?: result.reliabilityUpdates.size.takeIf { it > 0 } ?: 1
                _state.value = _state.value.copy(successMessage =
                    if (people == 1) "Reporte registrado. Se actualizó la confiabilidad del usuario."
                    else "Reporte registrado. Se actualizó la confiabilidad de $people usuarios.")
            } catch (error: CancellationException) {
                throw error
            } catch (_: java.io.IOException) {
                _state.value = _state.value.copy(errorMessage =
                    "No se pudo confirmar el envío. Revisa la lista de reportes antes de volver a enviarlo.")
            } catch (error: Exception) {
                _state.value = _state.value.copy(errorMessage = error.message ?:
                    "No se pudo confirmar el envío. Revisa la lista de reportes antes de volver a enviarlo.")
            } finally {
                _state.value = _state.value.copy(isLoading = false)
                if (refreshSelection) loadCandidates()
            }
        }
    }
}
