package com.example.proyecto_ubicasure.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import com.example.proyecto_ubicasure.network.StationBackend
import kotlinx.coroutines.CancellationException

class LoginViewModelFactory(
    private val userPrefs: UserPreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoginViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return LoginViewModel(userPrefs) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}


class LoginViewModel(private val userPrefs: UserPreferences) : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl(StationBackend.BASE_URL + "members/")
        .client(StationBackend.client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(LoginApi::class.java)

    private val _loginState = MutableStateFlow<String?>(null)
    val loginState: StateFlow<String?> = _loginState

    fun login(code: String) {
        if (_loginState.value == "loading") return
        _loginState.value = "loading"
        viewModelScope.launch {
            try {
                val response = api.login(mapOf("code" to code))
                val body = response.body()
                val miembro = body?.miembro
                val token = body?.token

                if (
                    response.isSuccessful &&
                    miembro != null &&
                    !token.isNullOrBlank() &&
                    miembro.stationId != null && miembro.stationId in 1L..4_294_967_295L
                ) {
                    userPrefs.saveUser(
                        email = miembro.email,
                        fullName = miembro.fullName,
                        station = miembro.station,
                        stationId = miembro.stationId,
                        position = miembro.position,
                        code = code,
                        token = token,
                        phone = miembro.phone
                    )

                    _loginState.value = "success"
                } else {
                    _loginState.value = if (response.isSuccessful && miembro != null && !token.isNullOrBlank()) "missing_station" else "error"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _loginState.value = "error"
            }
        }
    }
}
