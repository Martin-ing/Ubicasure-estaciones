package com.example.proyecto_ubicasure.login

data class StationSession(
    val email: String, val token: String, val station: String, val fullName: String,
    val stationId: Long = 0L, val position: String = ""
) {
    val isSignedIn: Boolean get() = email.isNotBlank() && email != "No user" && token.isNotBlank() && stationId in 1L..4_294_967_295L
}

