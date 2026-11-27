package com.example.proyecto_ubicasure.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.proyecto_ubicasure.MainActivity
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/** Solo se inicia tras una decisión explícita desde una pantalla visible. */
class LocationSharingService : Service() {
    companion object {
        const val ACTION_START = "com.example.proyecto_ubicasure.tracking.START"
        const val ACTION_STOP = "com.example.proyecto_ubicasure.tracking.STOP"
        private const val CHANNEL = "ubicasure_location_sharing"
        internal const val NOTIFICATION_ID = 7301
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS).callTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(10, TimeUnit.SECONDS).retryOnConnectionFailure(false).build()
    private lateinit var locationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var sessionJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var socket: WebSocket? = null
    private var requestId: String? = null
    private var target: TrackingTarget? = null
    private var generation = 0
    private var finishing = false
    private var opening = false
    private var authorizedHeader: String? = null
    private var authorizedStationId: Long? = null
    private var latestLocation: Location? = null
    private var trackingId: String? = null
    private var sequence = 0L
    private var lastSentElapsed = 0L
    private var lastAckElapsed = 0L
    private var lastCaptureTime = 0L
    private var phaseStartedElapsed = 0L

    override fun onCreate() {
        super.onCreate()
        LocationSharingManager.initialize(this)
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Ubicación compartida", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Control de la ubicación compartida durante la atención de una alerta"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LocationSharingManager.stop(this)
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        val nextId = intent.getStringExtra("requestId")
        if (!LocationSharingManager.owns(nextId)) { if (requestId == null) stopSelf(); return START_NOT_STICKY }
        if (requestId == nextId && !finishing) return START_NOT_STICKY
        cleanup(sendStop = true)
        finishing = false
        requestId = nextId
        target = TrackingTarget(intent.getStringExtra("alertId").orEmpty(), intent.getStringExtra("userEmail").orEmpty())
        phaseStartedElapsed = SystemClock.elapsedRealtime()
        try {
            val notification = notification("Preparando tu ubicación…", ongoing = true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else startForeground(NOTIFICATION_ID, notification)
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:alert-location").apply {
                setReferenceCounted(false)
                acquire(65 * 60 * 1000L)
            }
            val currentGeneration = generation
            sessionJob = scope.launch {
                try {
                    val prefs = UserPreferences(applicationContext)
                    val session = prefs.session.first()
                    check(session.isSignedIn) { "Vuelve a iniciar sesión para compartir tu ubicación." }
                    if (!isCurrent(currentGeneration)) return@launch
                    authorizedHeader = "Bearer ${session.token}"
                    authorizedStationId = session.stationId
                    startLocationUpdates(currentGeneration)
                    prefs.session.collect { current ->
                        if (isCurrent(currentGeneration) && (!current.isSignedIn || current.email != session.email || current.token != session.token || current.stationId != session.stationId)) {
                            finish(TrackingPhase.ENDED, "La sesión cambió. Vuelve a iniciar sesión antes de compartir.")
                        }
                    }
                } catch (e: CancellationException) { throw e } catch (e: Exception) { if (isCurrent(currentGeneration)) finish(TrackingPhase.CONNECTION_LOST, e.message ?: "No se pudo iniciar la transmisión.") }
            }
            handler.post(tick)
        } catch (_: Exception) {
            finish(TrackingPhase.CONNECTION_LOST, "No se pudo iniciar la ubicación. Revisa los permisos y vuelve a intentarlo.")
        }
        return START_NOT_STICKY
    }

    private fun isCurrent(value: Int): Boolean = !finishing && value == generation && LocationSharingManager.owns(requestId)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun startLocationUpdates(currentGeneration: Int) {
        check(ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            "Permite el acceso a tu ubicación precisa para compartirla."
        }
        LocationSharingManager.update(this, requestId, TrackingPhase.WAITING_LOCATION, "Buscando una ubicación reciente…")
        val request = LocationRequest.create().setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY)
            .setInterval(TrackingProtocol.INTERVAL_MS).setFastestInterval(TrackingProtocol.INTERVAL_MS).setMaxWaitTime(TrackingProtocol.INTERVAL_MS)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                if (!isCurrent(currentGeneration)) return
                result.lastLocation?.let { acceptLocation(it, currentGeneration) }
            }
        }
        locationCallback = callback
        locationClient.requestLocationUpdates(request, callback, Looper.getMainLooper()).addOnFailureListener {
            if (isCurrent(currentGeneration)) finish(TrackingPhase.CONNECTION_LOST, "No se pudo obtener tu ubicación. Activa el GPS y vuelve a intentar.")
        }
        // A cached location is used only if its monotonic timestamp is fresh.
        locationClient.lastLocation.addOnSuccessListener {
            if (it != null && isCurrent(currentGeneration)) acceptLocation(it, currentGeneration)
        }
    }

    private fun acceptLocation(location: Location, currentGeneration: Int) {
        if (!TrackingProtocol.isFreshFix(SystemClock.elapsedRealtimeNanos(), location.elapsedRealtimeNanos)) return
        if (!location.latitude.isFinite() || !location.longitude.isFinite() || location.time < lastCaptureTime) return
        latestLocation = Location(location)
        if (!opening && socket == null) openSocket(currentGeneration)
    }

    private fun openSocket(currentGeneration: Int) {
        val destination = target ?: return
        val authorization = authorizedHeader ?: return
        opening = true
        phaseStartedElapsed = SystemClock.elapsedRealtime()
        LocationSharingManager.update(this, requestId, TrackingPhase.CONNECTING, "Conectando con el seguimiento de la alerta…")
        updateNotification("Conectando con el usuario…")
        val request = runCatching {
            Request.Builder().url(TrackingProtocol.publisherUrl(StationBackend.BASE_URL, destination.alertId))
                .header("Authorization", authorization).build()
        }.getOrElse {
            finish(TrackingPhase.CONNECTION_LOST, "No se pudo preparar la conexión de seguimiento.")
            return
        }
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                handler.post { if (isCurrent(currentGeneration) && socket === webSocket) handleServerMessage(text) }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
                handler.post { if (isCurrent(currentGeneration) && socket === webSocket) finish(TrackingPhase.CONNECTION_LOST, "Conexión perdida. Puedes volver a transmitir tu ubicación.") }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handler.post { if (isCurrent(currentGeneration) && socket === webSocket) finish(TrackingPhase.CONNECTION_LOST, "Conexión perdida. Puedes volver a transmitir tu ubicación.") }
            }
            override fun onFailure(webSocket: WebSocket, error: Throwable, response: Response?) {
                response?.close()
                handler.post {
                    if (!isCurrent(currentGeneration) || socket !== webSocket) return@post
                    val code = response?.code
                    val phase = if (code == 404) TrackingPhase.ENDED else TrackingPhase.CONNECTION_LOST
                    val message = when (code) {
                        401 -> "La sesión no es válida. Vuelve a iniciar sesión."
                        403 -> "No tienes permiso o tu estación no está atendiendo esta alerta."
                        404 -> "La alerta o el seguimiento ya no están disponibles."
                        409 -> "La alerta está inactiva o aún existe una conexión anterior. Espera unos segundos y vuelve a intentar."
                        503 -> "No se pudo verificar tu estación. Vuelve a intentarlo en un momento."
                        else -> "Conexión perdida. Revisa tu conexión y vuelve a transmitir."
                    }
                    finish(phase, message)
                }
            }
        })
    }

    private fun handleServerMessage(text: String) {
        val event = TrackingProtocol.parseEvent(text) ?: run {
            finish(TrackingPhase.CONNECTION_LOST, "El servidor devolvió una respuesta de seguimiento inválida.")
            return
        }
        when (event.type) {
            "tracking.ready" -> {
                if (event.role != "publisher" || event.trackingId.isNullOrBlank() || event.stationId != authorizedStationId) {
                    finish(TrackingPhase.CONNECTION_LOST, "El servidor no confirmó la transmisión.")
                    return
                }
                trackingId = event.trackingId
                opening = false
                lastAckElapsed = SystemClock.elapsedRealtime()
                sendLatestLocation()
            }
            "location.ack" -> if (event.trackingId == trackingId && event.sequence != null && event.sequence in 1..sequence) {
                lastAckElapsed = SystemClock.elapsedRealtime()
                LocationSharingManager.update(this, requestId, TrackingPhase.SHARING, "Tu ubicación se comparte cada 5 segundos.", System.currentTimeMillis())
                updateNotification("Compartiendo tu ubicación cada 5 segundos")
            }
            "tracking.status" -> when (event.status) {
                "connection_lost" -> finish(TrackingPhase.CONNECTION_LOST, event.message ?: "Conexión perdida. Puedes volver a transmitir.")
                "stopped", "ended" -> finish(TrackingPhase.ENDED, event.message ?: "Seguimiento finalizado.")
            }
            "tracking.error" -> {
                if (event.code == "rate_limited") return
                val message = if (event.code == "invalid_timestamp") "La hora de la ubicación no coincide con el servidor. Revisa la fecha y hora del teléfono."
                    else event.message ?: "El servidor no aceptó la actualización de ubicación."
                finish(TrackingPhase.CONNECTION_LOST, message)
            }
        }
    }

    private fun sendLatestLocation() {
        if (trackingId == null || finishing) return
        val location = latestLocation ?: return
        if (!TrackingProtocol.isFreshFix(SystemClock.elapsedRealtimeNanos(), location.elapsedRealtimeNanos)) return
        if (location.time < lastCaptureTime) return
        try {
            val payload = TrackingProtocol.locationPayload(location.latitude, location.longitude,
                if (location.hasAccuracy()) location.accuracy else null, sequence + 1, location.time)
            val connection = socket ?: return
            // Do not accumulate old positions while the transport is blocked.
            if (connection.queueSize() > 16 * 1024 || !connection.send(payload)) {
                finish(TrackingPhase.CONNECTION_LOST, "Conexión perdida. No fue posible enviar la ubicación.")
                return
            }
            sequence += 1
            lastCaptureTime = location.time
            lastSentElapsed = SystemClock.elapsedRealtime()
        } catch (_: Exception) {
            finish(TrackingPhase.CONNECTION_LOST, "No se pudo preparar una ubicación válida. Activa el GPS y vuelve a intentar.")
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (finishing || !LocationSharingManager.owns(requestId)) return
            val now = SystemClock.elapsedRealtime()
            if (trackingId != null) {
                if (now - lastAckElapsed >= TrackingProtocol.ACK_TIMEOUT_MS) {
                    finish(TrackingPhase.CONNECTION_LOST, "Conexión perdida. El servidor dejó de confirmar tu ubicación.")
                    return
                }
                if (now - lastSentElapsed >= TrackingProtocol.INTERVAL_MS) sendLatestLocation()
            } else if (now - phaseStartedElapsed >= if (opening) 15_000L else 30_000L) {
                finish(TrackingPhase.CONNECTION_LOST, if (opening) "No se pudo conectar con el seguimiento. Vuelve a intentar."
                    else "No se obtuvo una ubicación reciente. Activa el GPS y vuelve a intentar.")
                return
            }
            handler.postDelayed(this, 500L)
        }
    }

    private fun finish(phase: TrackingPhase, message: String) {
        if (finishing) return
        finishing = true
        LocationSharingManager.update(this, requestId, phase, message)
        cleanup(sendStop = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else { @Suppress("DEPRECATION") stopForeground(true) }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < 33) {
            runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message, ongoing = false)) }
        }
        stopSelf()
    }

    private fun cleanup(sendStop: Boolean) {
        generation += 1
        handler.removeCallbacks(tick)
        sessionJob?.cancel()
        sessionJob = null
        locationCallback?.let { runCatching { locationClient.removeLocationUpdates(it) } }
        locationCallback = null
        socket?.let {
            if (sendStop) {
                it.send("{\"type\":\"tracking.stop\"}")
                if (!it.close(1000, "member_stopped")) it.cancel()
                // Let the explicit stop reach the server, then release any stuck socket.
                val previous = it
                handler.postDelayed({ previous.cancel() }, 1000L)
            } else it.cancel()
        }
        socket = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        latestLocation = null
        trackingId = null
        opening = false
        sequence = 0
        lastSentElapsed = 0
        lastAckElapsed = 0
        lastCaptureTime = 0
        authorizedHeader = null
        authorizedStationId = null
    }

    private fun notification(text: String, ongoing: Boolean): Notification {
        val destination = target
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            destination?.let { putExtra("alertId", it.alertId) }
        }
        val openPending = PendingIntent.getActivity(this, 7302, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Ubicación compartida")
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPending).setOngoing(ongoing).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE).setPriority(NotificationCompat.PRIORITY_LOW)
        if (ongoing) {
            val stop = Intent(this, LocationSharingService::class.java).setAction(ACTION_STOP)
            val pending = PendingIntent.getService(this, 7303, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dejar de transmitir", pending)
        } else builder.setAutoCancel(true)
        return builder.build()
    }

    private fun updateNotification(text: String) {
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text, ongoing = true)) }
    }

    override fun onDestroy() {
        val explicitlyStopped = LocationSharingManager.state.value.phase == TrackingPhase.IDLE
        if (!finishing && LocationSharingManager.owns(requestId)) {
            LocationSharingManager.update(this, requestId, TrackingPhase.CONNECTION_LOST, "Se interrumpió la transmisión. Puedes volver a compartir tu ubicación.")
        }
        finishing = true
        cleanup(sendStop = explicitlyStopped)
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        scope.cancel()
        super.onDestroy()
    }
}
