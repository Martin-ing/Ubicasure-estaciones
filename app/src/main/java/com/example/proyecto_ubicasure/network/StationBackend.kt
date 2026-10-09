package com.example.proyecto_ubicasure.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

data class FcmTokenRequest(val fcmToken: String)
data class AnalyzeImageRequest(val imageUrl: String)
data class UpdateContactRequest(val fullName: String, val phone: String)

interface StationApi {
    @GET("alerts")
    suspend fun nearbyAlerts(@Query("lat") latitude: Double, @Query("lon") longitude: Double): Response<JsonElement>

    @PUT("alerts/attend/{alertId}")
    suspend fun attendAlert(@Header("Authorization") authorization: String, @Path("alertId") alertId: String): Response<JsonElement>

    @GET("alerts/getbyStation/{station}")
    suspend fun stationAlerts(@Header("Authorization") authorization: String, @Path("station") station: String): Response<JsonElement>

    @POST("detection/analyze")
    suspend fun analyzeImage(@Header("Authorization") authorization: String, @Body request: AnalyzeImageRequest): Response<JsonElement>

    @PUT("members/fcmToken")
    suspend fun updateFcmToken(@Header("Authorization") authorization: String, @Body request: FcmTokenRequest): Response<JsonElement>

    @PUT("members/update/{email}")
    suspend fun updateContact(@Header("Authorization") authorization: String, @Path("email") email: String, @Body request: UpdateContactRequest): Response<JsonElement>

    @POST("members/link")
    suspend fun createTelegramLink(@Header("Authorization") authorization: String): Response<JsonElement>

}

object StationBackend {
    const val BASE_URL = "https://ubicasure-back-402661808663.us-central1.run.app/"
    val api: StationApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build())
        .addConverterFactory(GsonConverterFactory.create(Gson()))
        .build()
        .create(StationApi::class.java)
}

fun responseError(response: Response<*>): String = when (response.code()) {
    401, 403 -> "La sesión no es válida o no tienes permiso. Vuelve a iniciar sesión."
    404 -> "No se encontró el registro solicitado."
    429 -> "Hay demasiadas solicitudes. Inténtalo de nuevo en un momento."
    in 500..599 -> "El servidor no pudo completar la solicitud (${response.code()})."
    else -> "No se pudo completar la solicitud (${response.code()})."
}

