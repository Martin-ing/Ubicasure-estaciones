package com.example.proyecto_ubicasure.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.channels.BufferOverflow

data class FcmTokenRequest(val fcmToken: String)
data class PushTestRequest(val fcmToken: String)
data class PushTestResponse(val status: String? = null, val message: String? = null, val error: String? = null, val code: String? = null)
data class UpdateContactRequest(val fullName: String, val phone: String)
data class SessionMember(val email: String, val position: String)

object SessionInvalidations {
    private val events = MutableSharedFlow<String>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val tokens = events.asSharedFlow()
    internal fun invalidate(token: String) { events.tryEmit(token) }
}

interface StationApi {
    @GET("alerts")
    suspend fun nearbyAlerts(
        @Header("Authorization") authorization: String,
        @Query("lat") latitude: Double, @Query("lon") longitude: Double,
        @Query("stationId") stationId: Long
    ): Response<JsonElement>

    @PUT("alerts/attend/{alertId}")
    suspend fun attendAlert(@Header("Authorization") authorization: String, @Path("alertId") alertId: String): Response<JsonElement>

    @GET("alerts/getbyStation/{stationId}")
    suspend fun stationAlerts(@Header("Authorization") authorization: String, @Path("stationId") stationId: Long): Response<JsonElement>

    @GET("members/getByStation/{stationId}")
    suspend fun sessionMembers(@Header("Authorization") authorization: String, @Path("stationId") stationId: Long): Response<List<SessionMember>>

    @GET("stations/{stationId}/coverage")
    suspend fun coverage(@Header("Authorization") authorization: String, @Path("stationId") stationId: Long): Response<StationCoverageResponse>

    @PUT("stations/{stationId}/coverage")
    suspend fun updateCoverage(@Header("Authorization") authorization: String, @Path("stationId") stationId: Long,
        @Body request: UpdateCoverageRequest): Response<StationCoverageResponse>

    @GET("stations/details/{placeId}")
    suspend fun placeDetails(@Path("placeId") placeId: String): Response<StationPlaceDetails>

    @PUT("members/fcmToken")
    suspend fun updateFcmToken(@Header("Authorization") authorization: String, @Body request: FcmTokenRequest): Response<JsonElement>

    @POST("members/pushTest")
    suspend fun testPush(@Header("Authorization") authorization: String, @Body request: PushTestRequest): Response<PushTestResponse>

    @PUT("members/update/{email}")
    suspend fun updateContact(@Header("Authorization") authorization: String, @Path("email") email: String, @Body request: UpdateContactRequest): Response<JsonElement>

    @POST("members/link")
    suspend fun createTelegramLink(@Header("Authorization") authorization: String): Response<JsonElement>

}

object StationBackend {
    const val BASE_URL = "https://ubicasure-back-402661808663.us-central1.run.app/"
    val client: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val authorization = chain.request().header("Authorization")
                if (authorization?.startsWith("Bearer ") == true) {
                    val invalidToken = response.code == 403 && runCatching {
                        val body = Gson().fromJson(response.peekBody(4096).string(), JsonElement::class.java)
                        body.asJsonObject.get("msg")?.asString == "Token inválido o expirado."
                    }.getOrDefault(false)
                    if (response.code == 401 || invalidToken) SessionInvalidations.invalidate(authorization.removePrefix("Bearer "))
                }
                response
            }
            .build()
    val api: StationApi = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(Gson()))
        .build()
        .create(StationApi::class.java)
}

fun responseError(response: Response<*>): String {
    val message = runCatching {
        val body = Gson().fromJson(response.errorBody()?.string(), JsonElement::class.java)
        (body?.asJsonObject?.get("error") ?: body?.asJsonObject?.get("msg"))?.asString
    }.getOrNull()
    if (!message.isNullOrBlank() && response.code() < 500) return message
    return when (response.code()) {
        401 -> "La sesión ya no es válida. Vuelve a iniciar sesión."
        403 -> "No tienes permiso para realizar esta acción en la estación."
        404 -> "No se encontró el registro solicitado."
        429 -> "Hay demasiadas solicitudes. Inténtalo de nuevo en un momento."
        503 -> "No se pudo verificar tu estación por un problema temporal. Vuelve a intentarlo."
        in 500..599 -> "El servidor no pudo completar la solicitud (${response.code()})."
        else -> "No se pudo completar la solicitud (${response.code()})."
    }
}

