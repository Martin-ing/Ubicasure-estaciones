package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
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
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path

data class ChatUserProfile(
    val email: String? = null,
    val fullName: String? = null,
    val phone: String? = null,
    val birthDate: String? = null,
    val bloodType: String? = null,
    val telegramUsername: String? = null,
    val age: Int? = null,
    val reliability: Int? = null
)

data class ChatUserProfileState(val loading: Boolean = false, val profile: ChatUserProfile? = null, val error: String? = null)

interface ChatUserProfileApi {
    @GET("users/profileForChat/{chatId}")
    suspend fun profile(@Header("Authorization") authorization: String, @Path("chatId") chatId: String): Response<ChatUserProfile>
}

class ChatUserProfileViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val api = Retrofit.Builder().client(StationBackend.client).baseUrl(StationBackend.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create()).build().create(ChatUserProfileApi::class.java)
    private val _state = MutableStateFlow(ChatUserProfileState())
    val state: StateFlow<ChatUserProfileState> = _state
    private var request: Job? = null
    private var generation = 0

    fun load(chatId: String) {
        request?.cancel()
        val current = ++generation
        _state.value = ChatUserProfileState(loading = true)
        request = viewModelScope.launch {
            try {
                val response = api.profile(prefs.getAuthorizationHeader(), chatId)
                if (!response.isSuccessful) error(responseError(response))
                val profile = response.body() ?: error("No se recibió la información del usuario.")
                if (current == generation) _state.value = ChatUserProfileState(profile = profile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (current == generation) _state.value = ChatUserProfileState(
                    error = error.message ?: "No se pudo consultar la información del usuario.")
            }
        }
    }

    fun clear() {
        generation++
        request?.cancel()
        request = null
        _state.value = ChatUserProfileState()
    }

    override fun onCleared() {
        clear()
        super.onCleared()
    }
}
