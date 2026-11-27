package com.example.proyecto_ubicasure.viewModels

import com.example.proyecto_ubicasure.network.StationBackend
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.normalizeGuatemalaPhone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

data class RegisterMemberState(
    val isLoading: Boolean = false,
    val success: Boolean = false,
    val generatedCode: String? = null,
    val errorMessage: String? = null
)

data class RegisterMemberRequest(
    val email: String,
    val fullName: String,
    val phone: String,
    val position: String
)

data class RegisterMemberResponse(
    val msg: String,
    val code: String
)

data class MemberResponse(
    val email: String,
    val fullName: String,
    val phone: String,
    val position: String,
    val station: String,
    val stationId: Long
)

interface MembersApi {
    @GET("members/getByStation/{stationId}")
    suspend fun getMembersByStation(
        @Header("Authorization") authorization: String,
        @Path("stationId") stationId: Long
    ): List<MemberResponse>

    @POST("members")
    suspend fun registerMember(
        @Header("Authorization") authorization: String,
        @Body body: RegisterMemberRequest
    ): RegisterMemberResponse
}

class RegisterMemberViewModel(context: Context) : ViewModel() {

    private val userPrefs = UserPreferences(context)
    private val _station = MutableStateFlow("")
    val station: StateFlow<String> = _station

    private val _state = MutableStateFlow(RegisterMemberState())
    val state: StateFlow<RegisterMemberState> = _state

    private val retrofit = Retrofit.Builder()
        .client(StationBackend.client)
        .baseUrl(StationBackend.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val membersApi = retrofit.create(MembersApi::class.java)

    init {
        viewModelScope.launch {
            userPrefs.station.collect { st -> _station.value = st }
        }
    }

    fun registerMember(
        email: String,
        fullName: String,
        phone: String
    ) {
        viewModelScope.launch {
            if (email.isBlank() || fullName.isBlank() || phone.isBlank()) {
                _state.value = RegisterMemberState(
                    errorMessage = "Por favor completa todos los campos."
                )
                return@launch
            }

            val normalizedPhone = normalizeGuatemalaPhone(phone)
            if (normalizedPhone == null) {
                _state.value = RegisterMemberState(errorMessage = "Ingresa un teléfono de Guatemala de 8 dígitos, con +502 opcional.")
                return@launch
            }

            _state.value = RegisterMemberState(isLoading = true)

            try {
                val authorization = userPrefs.getAuthorizationHeader()

                val members = membersApi.getMembersByStation(
                    authorization = authorization,
                    stationId = userPrefs.session.first().stationId
                )

                val exists = members.any {
                    it.email.equals(email, ignoreCase = true)
                }

                if (exists) {
                    _state.value = RegisterMemberState(
                        errorMessage = "El correo ya está en uso por otro miembro."
                    )
                    return@launch
                }

                val request = RegisterMemberRequest(
                    email = email.trim(),
                    fullName = fullName.trim(),
                    phone = normalizedPhone,
                    position = "Miembro"
                )

                val response = membersApi.registerMember(
                    authorization = authorization,
                    body = request
                )

                _state.value = RegisterMemberState(
                    success = true,
                    generatedCode = response.code
                )
            } catch (e: HttpException) {
                _state.value = RegisterMemberState(
                    errorMessage = when (e.code()) {
                        401 -> "La sesión ha expirado o el token no es válido."
                        403 -> "No tienes permiso para registrar este miembro."
                        503 -> "No se pudo verificar tu estación. Vuelve a intentarlo."
                        409 -> "El correo ya está en uso por otro miembro."
                        else -> "Error ${e.code()}: ${e.message()}"
                    }
                )
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.value = RegisterMemberState(
                    errorMessage = "Error: ${e.message}"
                )
            } finally {
                _state.value = _state.value.copy(isLoading = false)
            }
        }
    }
}
