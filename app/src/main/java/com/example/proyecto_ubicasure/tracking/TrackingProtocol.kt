package com.example.proyecto_ubicasure.tracking

import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TrackingTarget(val alertId: String, val userEmail: String)

enum class TrackingPhase { IDLE, CONNECTING, WAITING_LOCATION, SHARING, CONNECTION_LOST, ENDED }

data class TrackingState(
    val target: TrackingTarget? = null,
    val phase: TrackingPhase = TrackingPhase.IDLE,
    val requestId: String? = null,
    val message: String? = null,
    val lastUpdateAt: Long? = null
) {
    val isRunning: Boolean get() = phase in setOf(TrackingPhase.CONNECTING, TrackingPhase.WAITING_LOCATION, TrackingPhase.SHARING)
    val canRetry: Boolean get() = target != null && phase == TrackingPhase.CONNECTION_LOST
}

data class TrackingServerEvent(
    val type: String,
    val trackingId: String? = null,
    val role: String? = null,
    val status: String? = null,
    val reason: String? = null,
    val code: String? = null,
    val message: String? = null,
    val sequence: Long? = null,
    val stationId: Long? = null,
    val station: String? = null
)

object TrackingProtocol {
    const val INTERVAL_MS = 5_000L
    const val MAX_FIX_AGE_MS = 10_000L
    const val ACK_TIMEOUT_MS = 15_000L
    private val gson = Gson()

    fun publisherUrl(baseUrl: String, alertId: String): String {
        require(alertId.matches(Regex("[1-9][0-9]{0,19}"))) { "El identificador de alerta no es válido." }
        val base = URI(baseUrl)
        require(base.scheme in setOf("https", "http") && !base.host.isNullOrBlank() && base.userInfo == null && base.rawQuery == null && base.fragment == null)
        val scheme = if (base.scheme == "https") "wss" else "ws"
        return "$scheme://${base.rawAuthority}${base.rawPath.orEmpty().trimEnd('/')}/alerts/tracking/publish?alertId=$alertId"
    }

    fun isFreshFix(nowNanos: Long, fixNanos: Long): Boolean =
        fixNanos > 0 && nowNanos >= fixNanos && (nowNanos - fixNanos) / 1_000_000 <= MAX_FIX_AGE_MS

    fun locationPayload(latitude: Double, longitude: Double, accuracyMeters: Float?, sequence: Long, capturedAtMs: Long): String {
        require(latitude.isFinite() && latitude in -90.0..90.0 && longitude.isFinite() && longitude in -180.0..180.0)
        require(sequence >= 0 && sequence <= 9_007_199_254_740_991L && capturedAtMs > 0)
        require(accuracyMeters == null || accuracyMeters.isFinite() && accuracyMeters in 0f..100_000f)
        val date = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return gson.toJson(mapOf(
            "type" to "location.update", "latitude" to latitude, "longitude" to longitude,
            "accuracyMeters" to accuracyMeters, "sequence" to sequence, "capturedAt" to date.format(Date(capturedAtMs))
        ))
    }

    fun parseEvent(text: String): TrackingServerEvent? = runCatching {
        val json = gson.fromJson(text, JsonObject::class.java) ?: return null
        fun string(name: String): String? = json.get(name)?.takeUnless { it.isJsonNull }?.asString
        val type = string("type")?.takeIf { it.isNotBlank() } ?: return null
        TrackingServerEvent(type, string("trackingId"), string("role"), string("status"), string("reason"),
            string("code"), string("message"), json.get("sequence")?.takeUnless { it.isJsonNull }?.asLong,
            json.get("stationId")?.takeUnless { it.isJsonNull }?.asLong, string("station"))
    }.getOrNull()
}
