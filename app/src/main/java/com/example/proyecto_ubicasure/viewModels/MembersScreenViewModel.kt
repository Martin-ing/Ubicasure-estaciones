package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

// Representa un miembro según la respuesta de la API
data class Member(
    val email: String,
    val fullName: String,
    val phone: String,
    val position: String,
    val station: String,
    val code: String
)

// Estado de la pantalla
data class MembersState(
    val isLoading: Boolean = false,
    val members: List<Member> = emptyList(),
    val error: String? = null
)

interface MembersApi2 {
    @GET("members/getByStation/{station}")
    suspend fun getMembersByStation(@Path("station") station: String): List<Member>
}

class MembersViewModel : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val membersApi = retrofit.create(MembersApi2::class.java)

    private val _state = MutableStateFlow(MembersState())
    val state: StateFlow<MembersState> = _state

    fun fetchMembers(station: String) {
        if (station.isBlank()) return

        viewModelScope.launch {
            _state.value = MembersState(isLoading = true)
            try {
                val membersList = membersApi.getMembersByStation(station)
                _state.value = MembersState(members = membersList)
            } catch (e: Exception) {
                _state.value = MembersState(error = "Error al obtener miembros: ${e.message}")
            }
        }
    }
}
