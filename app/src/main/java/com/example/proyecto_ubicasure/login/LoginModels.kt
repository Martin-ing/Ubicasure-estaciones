package com.example.proyecto_ubicasure.login

import retrofit2.http.Body
import retrofit2.http.POST

interface LoginApi {
    @POST("login")
    suspend fun login(@Body body: Map<String, String>): retrofit2.Response<LoginResponse>
}

data class LoginResponse(
    val msg: String,
    val token: String?,
    val miembro: Miembro?
)

data class Miembro(
    val email: String,
    val fullName: String,
    val phone: String = "",
    val station: String,
    val position: String,
    val stationId: Long? = null
)

