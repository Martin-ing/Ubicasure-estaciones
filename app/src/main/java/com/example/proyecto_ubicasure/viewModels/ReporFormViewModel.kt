package com.example.proyecto_ubicasure.viewModels


import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

interface ReportsApiget {
    @POST("reports/")
    suspend fun createReport(@Body body: Map<String, String>): retrofit2.Response<ReportResponse>
}

data class ReportResponse(
    val message: String?,
    val reportId: Int?
)

data class ReportFormState(
    val isLoading: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

class ReportFormViewModel : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val reportsApi = retrofit.create(ReportsApiget::class.java)

    private val _state = MutableStateFlow(ReportFormState())
    val state: StateFlow<ReportFormState> = _state

    fun sendReport(
        stationName: String,
        memberCode: String,
        userEmail: String,
        content: String
    ) {
        if (stationName.isBlank() || memberCode.isBlank() || userEmail.isBlank() || content.isBlank()) {
            _state.value = ReportFormState(errorMessage = "Todos los campos son obligatorios.")
            return
        }

        viewModelScope.launch {
            Log.d("ReportFormVM", "Iniciando POST de reporte...")

            _state.value = ReportFormState(isLoading = true)
            try {
                val body = mapOf(
                    "stationName" to stationName,
                    "memberCode" to memberCode,
                    "userEmail" to userEmail,
                    "content" to content
                )

                Log.d("ReportFormVM", "Cuerpo del POST: $body")

                val response = reportsApi.createReport(body)

                Log.d("ReportFormVM", "Respuesta HTTP: ${response.code()}")

                if (response.isSuccessful) {
                    Log.d("ReportFormVM", "Respuesta exitosa: ${response.body()}")
                    _state.value = ReportFormState(
                        successMessage = response.body()?.message ?: "Reporte enviado con éxito."
                    )
                } else {
                    val errorBody = response.errorBody()?.string()
                    Log.e("ReportFormVM", "Error HTTP: ${response.code()} - $errorBody")
                    _state.value = ReportFormState(
                        errorMessage = "Error ${response.code()}: $errorBody"
                    )
                }
            } catch (e: Exception) {
                Log.e("ReportFormVM", "Excepción: ${e.message}", e)
                _state.value = ReportFormState(errorMessage = "Error: ${e.message}")
            }
        }
    }

}