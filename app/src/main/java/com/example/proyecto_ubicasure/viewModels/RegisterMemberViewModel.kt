package com.example.proyecto_ubicasure.viewModels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

data class RegisterMemberState(
    val isLoading: Boolean = false,
    val success: Boolean = false,
    val errorMessage: String? = null
)

data class RegisterMemberRequest(
    val email: String,
    val fullName: String,
    val phone: String,
    val position: String,
    val station: String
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
    val code: String
)

interface MembersApi {
    @GET("members/getByStation/{station}")
    suspend fun getMembersByStation(@Path("station") station: String): List<MemberResponse>

    @POST("members")
    suspend fun registerMember(@Body body: RegisterMemberRequest): RegisterMemberResponse
}

class RegisterMemberViewModel(context: Context) : ViewModel() {

    private val userPrefs = UserPreferences(context)
    private val _station = MutableStateFlow("")
    val station: StateFlow<String> = _station

    private val _state = MutableStateFlow(RegisterMemberState())
    val state: StateFlow<RegisterMemberState> = _state

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val membersApi = retrofit.create(MembersApi::class.java)

    init {
        viewModelScope.launch {
            userPrefs.station.collect { st -> _station.value = st }
        }
    }

    fun registerMember(email: String, fullName: String, phone: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            if (email.isBlank() || fullName.isBlank() || phone.isBlank()) {
                _state.value = RegisterMemberState(errorMessage = "Por favor completa todos los campos.")
                return@launch
            }

            _state.value = RegisterMemberState(isLoading = true)

            try {
                // Verificar si el correo ya existe
                val members = membersApi.getMembersByStation(_station.value)
                val exists = members.any { it.email.equals(email, ignoreCase = true) }

                if (exists) {
                    _state.value = RegisterMemberState(errorMessage = "El correo ya está en uso por otro miembro.")
                    return@launch
                }

                // Registrar nuevo miembro
                val request = RegisterMemberRequest(
                    email = email,
                    fullName = fullName,
                    phone = phone,
                    position = "miembro",
                    station = _station.value
                )

                membersApi.registerMember(request)
                _state.value = RegisterMemberState(success = true)
                onSuccess()

            } catch (e: Exception) {
                _state.value = RegisterMemberState(errorMessage = "Error: ${e.message}")
            } finally {
                _state.value = _state.value.copy(isLoading = false)
            }
        }
    }
}
