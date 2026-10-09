package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface ReportsApiget {

    @POST("reports/")
    suspend fun createReport(
        @Header("Authorization") authorization: String,
        @Body body: Map<String, String>
    ): retrofit2.Response<ReportResponse>

    @PUT("users/reliability/{email}")
    suspend fun updateReliability(
        @Header("Authorization") authorization: String,
        @Path("email") email: String,
        @Body body: ReliabilityRequest
    ): retrofit2.Response<ReliabilityResponse>
}

data class ReportResponse(
    val message: String?,
    val reportId: Int?
)

data class ReliabilityRequest(
    val reliability: Int
)

data class ReliabilityResponse(
    val msg: String?
)

data class ReportFormState(
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

class ReportFormViewModel(
    private val userPrefs: UserPreferences
) : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl(
            "https://ubicasure-back-402661808663.us-central1.run.app/"
        )
        .addConverterFactory(
            GsonConverterFactory.create()
        )
        .build()

    private val reportsApi =
        retrofit.create(ReportsApiget::class.java)

    private val _state =
        MutableStateFlow(ReportFormState())

    val state: StateFlow<ReportFormState> =
        _state

    fun sendReport(
        stationName: String,
        memberEmail: String,
        userEmail: String,
        content: String,
        isTruthful: Boolean
    ) {

        if (
            stationName.isBlank() ||
            memberEmail.isBlank() ||
            userEmail.isBlank() ||
            content.isBlank()
        ) {
            _state.value = ReportFormState(
                errorMessage = "Todos los campos son obligatorios."
            )

            return
        }

        viewModelScope.launch {

            _state.value =
                ReportFormState(
                    isLoading = true
                )

            try {
                val authorization =
                    userPrefs.getAuthorizationHeader()
                val reportBody = mapOf(
                    "stationName" to stationName,
                    "memberEmail" to memberEmail,
                    "userEmail" to userEmail,
                    "content" to content
                )

                val reportResponse =
                    reportsApi.createReport(
                        authorization = authorization,
                        body = reportBody
                    )

                if (!reportResponse.isSuccessful) {

                    val errorBody =
                        reportResponse
                            .errorBody()
                            ?.string()

                    _state.value =
                        ReportFormState(
                            errorMessage = when (
                                reportResponse.code()
                            ) {

                                401 ->
                                    "La sesión ha expirado o el token no es válido."

                                403 ->
                                    "No tienes permiso para generar reportes."

                                404 ->
                                    "No se encontró el usuario o recurso solicitado."

                                else ->
                                    "Error ${reportResponse.code()}: $errorBody"
                            }
                        )

                    return@launch
                }
                val reliability =
                    if (isTruthful) {
                        100
                    } else {
                        0
                    }

                val reliabilityResponse =
                    reportsApi.updateReliability(
                        authorization = authorization,
                        email = userEmail,
                        body = ReliabilityRequest(
                            reliability = reliability
                        )
                    )

                if (!reliabilityResponse.isSuccessful) {

                    val errorBody =
                        reliabilityResponse
                            .errorBody()
                            ?.string()

                    _state.value =
                        ReportFormState(
                            errorMessage = when (
                                reliabilityResponse.code()
                            ) {

                                400 ->
                                    "El valor de confiabilidad enviado no es válido."

                                401 ->
                                    "La sesión ha expirado o el token no es válido."

                                403 ->
                                    "No tienes permiso para modificar la confiabilidad."

                                404 ->
                                    "El reporte fue creado, pero el usuario no fue encontrado para actualizar su confiabilidad."

                                else ->
                                    "El reporte fue creado, pero ocurrió un error al actualizar la confiabilidad: $errorBody"
                            }
                        )

                    return@launch
                }
                _state.value =
                    ReportFormState(
                        successMessage =
                            if (isTruthful) {
                                "Reporte enviado. La confiabilidad del usuario fue establecida en 100."
                            } else {
                                "Reporte enviado. La confiabilidad del usuario fue establecida en 0."
                            }
                    )

            } catch (e: Exception) {

                _state.value =
                    ReportFormState(
                        errorMessage =
                            "Error: ${e.message}"
                    )
            }
        }
    }
}