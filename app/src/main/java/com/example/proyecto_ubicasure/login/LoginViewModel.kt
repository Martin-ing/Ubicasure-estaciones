package com.example.proyecto_ubicasure.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import androidx.lifecycle.ViewModelProvider

class LoginViewModelFactory(
    private val userPrefs: UserPreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LoginViewModel::class.java)) {
            return LoginViewModel(userPrefs) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

interface LoginApi {
    @POST("login")
    suspend fun login(@Body body: Map<String, String>): retrofit2.Response<LoginResponse>
}

data class LoginResponse(
    val msg: String,
    val miembro: Miembro?
)

data class Miembro(
    val email: String,
    val station: String,
    val position: String,
    val code: String
)

class LoginViewModel(private val userPrefs: UserPreferences) : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/members/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(LoginApi::class.java)

    private val _loginState = MutableStateFlow<String?>(null)
    val loginState: StateFlow<String?> = _loginState

    fun login(code: String) {
        viewModelScope.launch {
            try {
                val response = api.login(mapOf("code" to code))
                if (response.isSuccessful && response.body()?.miembro != null) {
                    val miembro = response.body()!!.miembro!!
                    userPrefs.saveUser(
                        email = miembro.email,
                        station = miembro.station,
                        position = miembro.position,
                        code = code
                    )
                    _loginState.value = "success"
                } else {
                    _loginState.value = "error"
                }
            } catch (e: Exception) {
                _loginState.value = "error"
            }
        }
    }
}