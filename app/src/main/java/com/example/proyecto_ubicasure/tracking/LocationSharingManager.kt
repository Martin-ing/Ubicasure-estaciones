package com.example.proyecto_ubicasure.tracking

import android.Manifest
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.app.NotificationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Estado compartido por el mapa y el servicio, sin guardar coordenadas ni tokens. */
object LocationSharingManager {
    private const val PREFS = "station_location_sharing"
    private val mutableState = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = mutableState.asStateFlow()
    private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val alertId = prefs.getString("alertId", null) ?: return
        val target = TrackingTarget(alertId, prefs.getString("userEmail", "").orEmpty())
        mutableState.value = TrackingState(target, TrackingPhase.CONNECTION_LOST,
            message = "La transmisión se interrumpió. Puedes volver a compartir tu ubicación.")
    }

    @Suppress("DEPRECATION")
    fun start(context: Context, target: TrackingTarget): String? {
        initialize(context)
        if (mutableState.value.isRunning && mutableState.value.target?.alertId == target.alertId) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return "Permite el acceso a tu ubicación precisa para compartirla."
        }
        if (!target.alertId.matches(Regex("[1-9][0-9]{0,19}"))) return "No se recibió un identificador de alerta válido."
        val requestId = UUID.randomUUID().toString()
        mutableState.value = TrackingState(target, TrackingPhase.CONNECTING, requestId, "Iniciando transmisión…")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("alertId", target.alertId).putString("userEmail", target.userEmail).apply()
        return try {
            val intent = Intent(context, LocationSharingService::class.java).apply {
                action = LocationSharingService.ACTION_START
                putExtra("alertId", target.alertId)
                putExtra("userEmail", target.userEmail)
                putExtra("requestId", requestId)
            }
            context.packageManager.getServiceInfo(ComponentName(context, LocationSharingService::class.java), 0)
            ContextCompat.startForegroundService(context.applicationContext, intent)
            null
        } catch (_: Exception) {
            context.applicationContext.stopService(Intent(context, LocationSharingService::class.java))
            val error = "No se pudo iniciar el servicio de ubicación. Revisa los permisos y vuelve a intentarlo."
            update(context, requestId, TrackingPhase.CONNECTION_LOST, error)
            error
        }
    }

    fun stop(context: Context) {
        mutableState.value = TrackingState()
        clearSavedTarget(context)
        context.applicationContext.stopService(Intent(context, LocationSharingService::class.java))
        context.getSystemService(NotificationManager::class.java).cancel(LocationSharingService.NOTIFICATION_ID)
    }

    internal fun owns(requestId: String?): Boolean = requestId != null && mutableState.value.requestId == requestId

    internal fun update(context: Context, requestId: String?, phase: TrackingPhase, message: String? = null, lastUpdateAt: Long? = null) {
        if (!owns(requestId)) return
        mutableState.value = mutableState.value.copy(phase = phase, message = message,
            lastUpdateAt = lastUpdateAt ?: mutableState.value.lastUpdateAt)
        if (phase == TrackingPhase.ENDED || phase == TrackingPhase.IDLE) clearSavedTarget(context)
    }

    private fun clearSavedTarget(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
