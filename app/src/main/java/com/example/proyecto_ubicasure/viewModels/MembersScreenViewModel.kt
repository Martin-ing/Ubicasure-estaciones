package com.example.proyecto_ubicasure.viewModels

import com.example.proyecto_ubicasure.network.StationBackend
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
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
import retrofit2.http.PUT
import retrofit2.http.Path

data class Member(
    val email: String,
    val fullName: String,
    val phone: String,
    val position: String,
    val station: String,
    val stationId: Long
)

data class UpdateMemberRequest(
    val fullName: String,
    val phone: String
)

data class UpdateMemberResponse(
    val msg: String
)

data class MembersState(
    val isLoading: Boolean = false,
    val members: List<Member> = emptyList(),
    val error: String? = null,

    val resettingEmail: String? = null,
    val generatedCode: String? = null,
    val generatedCodeFor: String? = null,
    val resetError: String? = null,

    val updatingEmail: String? = null,
    val updateError: String? = null
)

data class ResetCodeRequest(
    val email: String
)

data class ResetCodeResponse(
    val msg: String,
    val code: String
)

interface MembersApi2 {
    @PUT("members/update/{email}")
    suspend fun updateMember(
        @Header("Authorization") authorization: String,
        @Path("email") email: String,
        @Body request: UpdateMemberRequest
    ): UpdateMemberResponse

    @GET("members/getByStation/{stationId}")
    suspend fun getMembersByStation(
        @Header("Authorization") authorization: String,
        @Path("stationId") stationId: Long
    ): List<Member>

    @PUT("members/resetCode")
    suspend fun resetCode(
        @Header("Authorization") authorization: String,
        @Body body: ResetCodeRequest
    ): ResetCodeResponse
}

class MembersViewModelFactory(
    private val userPrefs: UserPreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MembersViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MembersViewModel(userPrefs) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

class MembersViewModel(
    private val userPrefs: UserPreferences
) : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .client(StationBackend.client)
        .baseUrl(StationBackend.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val membersApi = retrofit.create(MembersApi2::class.java)

    private val _state = MutableStateFlow(MembersState())
    val state: StateFlow<MembersState> = _state

    fun resetCode(email: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                resettingEmail = email,
                resetError = null
            )

            try {
                val authorization = userPrefs.getAuthorizationHeader()
                val response = membersApi.resetCode(
                    authorization = authorization,
                    body = ResetCodeRequest(email = email)
                )

                _state.value = _state.value.copy(
                    resettingEmail = null,
                    generatedCode = response.code,
                    generatedCodeFor = email
                )
            } catch (e: HttpException) {
                _state.value = _state.value.copy(
                    resettingEmail = null,
                    resetError = when (e.code()) {
                        401 -> "La sesión ha expirado o el token no es válido."
                        403 -> "No tienes permiso para generar una nueva key."
                        else -> "Error al generar nueva clave: ${e.message()}"
                    }
                )
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.value = _state.value.copy(
                    resettingEmail = null,
                    resetError = "Error al generar nueva clave: ${e.message}"
                )
            }
        }
    }

    fun clearGeneratedCode() {
        _state.value = _state.value.copy(
            generatedCode = null,
            generatedCodeFor = null
        )
    }

    fun fetchMembers(stationId: Long) {
        if (stationId <= 0L) return

        viewModelScope.launch {
            _state.value = MembersState(isLoading = true)
            try {
                val authorization = userPrefs.getAuthorizationHeader()
                val membersList = membersApi.getMembersByStation(
                    authorization = authorization,
                    stationId = stationId
                )
                membersList.firstOrNull { it.email == userPrefs.session.first().email }?.let { userPrefs.savePosition(it.position) }
                _state.value = MembersState(members = membersList)
            } catch (e: HttpException) {
                _state.value = MembersState(
                    error = when (e.code()) {
                        401 -> "La sesión ha expirado o el token no es válido."
                        403 -> "No tienes permiso para consultar los miembros."
                        503 -> "No se pudo verificar tu estación. Vuelve a intentarlo."
                        else -> "Error al obtener miembros: ${e.message()}"
                    }
                )
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.value = MembersState(
                    error = "Error al obtener miembros: ${e.message}"
                )
            }
        }
    }

    fun updateMember(
        email: String,
        fullName: String,
        phone: String,
        currentStationId: Long,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                updatingEmail = email,
                updateError = null
            )

            try {
                val normalizedPhone = normalizeGuatemalaPhone(phone)
                    ?: error("Ingresa un teléfono de Guatemala de 8 dígitos, con +502 opcional.")
                val request = UpdateMemberRequest(
                    fullName = fullName,
                    phone = normalizedPhone
                )

                val authorization = userPrefs.getAuthorizationHeader()
                membersApi.updateMember(
                    authorization = authorization,
                    email = email,
                    request = request
                )

                if (email == userPrefs.session.first().email) {
                    userPrefs.saveContact(fullName, normalizedPhone)
                }

                _state.value = _state.value.copy(
                    updatingEmail = null,
                    updateError = null
                )

                fetchMembers(currentStationId)
                onSuccess()
            } catch (e: HttpException) {
                _state.value = _state.value.copy(
                    updatingEmail = null,
                    updateError = when (e.code()) {
                        401 -> "La sesión ha expirado o el token no es válido."
                        403 -> "No tienes permiso para editar este miembro."
                        404 -> "Miembro no encontrado."
                        else -> "Error al actualizar miembro: ${e.message()}"
                    }
                )
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.value = _state.value.copy(
                    updatingEmail = null,
                    updateError = "Error al actualizar miembro: ${e.message}"
                )
            }
        }
    }
}
