package com.example.proyecto_ubicasure.notifications

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.FcmTokenRequest
import com.example.proyecto_ubicasure.network.StationBackend
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) continuation.resume(task.result)
            else continuation.resumeWithException(task.exception ?: IOException("No se pudo completar la operación de Firebase."))
        }
    }
}

object PushRegistration {
    const val WORK_NAME = "ubicasure_register_fcm"
    private val sessionLock = Mutex()
    private fun store(context: Context) = context.applicationContext.getSharedPreferences("station_push", Context.MODE_PRIVATE)

    fun isSignedIn(context: Context): Boolean = store(context).getBoolean("signed_in", false)

    fun isRegistered(context: Context): Boolean = store(context).let {
        it.getBoolean("registered", false) && it.getBoolean("signed_in", false) &&
            !it.getString("active_email", null).isNullOrBlank() &&
            it.getString("active_email", null) == it.getString("registered_email", null) &&
            it.getLong("active_station", 0L) == it.getLong("registered_station", -1L)
    }
    fun lastError(context: Context): String? = store(context).getString("last_error", null)

    fun onSessionChanged(context: Context, signedIn: Boolean, email: String = "", stationId: Long = 0L) {
        val prefs = store(context)
        val changed = prefs.getString("active_email", null) != email || prefs.getLong("active_station", 0L) != stationId
        prefs.edit().putBoolean("signed_in", signedIn).putString("active_email", email).putLong("active_station", stationId).apply {
            if (changed || !signedIn) putBoolean("registered", false).remove("last_error")
        }.apply()
        FirebaseMessaging.getInstance().isAutoInitEnabled = signedIn
        if (signedIn) enqueue(context) else WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun onNewToken(context: Context) {
        store(context).edit().putBoolean("registered", false).apply()
        if (isSignedIn(context)) enqueue(context)
    }

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<FcmTokenWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Si el token rota durante un registro, el siguiente trabajo enviará el token nuevo.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    suspend fun register(context: Context): ListenableWorker.Result = sessionLock.withLock {
        val session = UserPreferences(context.applicationContext).session.first()
        if (!session.isSignedIn || !isSignedIn(context)) return@withLock ListenableWorker.Result.success()
        try {
            val fcmToken = withTimeout(30_000) { FirebaseMessaging.getInstance().token.awaitTask() }
            val response = StationBackend.api.updateFcmToken("Bearer ${session.token}", FcmTokenRequest(fcmToken))
            val current = UserPreferences(context.applicationContext).session.first()
            if (current.email != session.email || current.stationId != session.stationId || !current.isSignedIn || !isSignedIn(context)) {
                return@withLock ListenableWorker.Result.success()
            }
            when {
                response.isSuccessful -> {
                    store(context).edit().putString("registered_token", fcmToken).putBoolean("registered", true)
                        .putString("registered_email", session.email).putLong("registered_station", session.stationId).remove("last_error").apply()
                    Log.i("UbicasurePush", "event=registration_confirmed")
                    ListenableWorker.Result.success()
                }
                response.code() in listOf(408, 409, 429) || response.code() >= 500 -> {
                    store(context).edit().putBoolean("registered", false)
                        .putString("last_error", "El servidor no pudo confirmar el registro de este teléfono. Se volverá a intentar.").apply()
                    Log.w("UbicasurePush", "event=registration_retry http=${response.code()}")
                    ListenableWorker.Result.retry()
                }
                else -> {
                    store(context).edit().putBoolean("registered", false)
                        .putString("last_error", "No se pudo registrar este teléfono. Vuelve a iniciar sesión y actualiza los avisos.").apply()
                    Log.w("UbicasurePush", "event=registration_rejected http=${response.code()}")
                    ListenableWorker.Result.failure()
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            store(context).edit().putBoolean("registered", false).putString("last_error", "Firebase tardó en responder. Se volverá a intentar el registro.").apply()
            ListenableWorker.Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store(context).edit().putBoolean("registered", false).putString("last_error", "No se pudo completar el registro de avisos. Revisa tu conexión.").apply()
            Log.w("UbicasurePush", "event=registration_error type=${e.javaClass.simpleName}")
            ListenableWorker.Result.retry()
        }
    }

    suspend fun logout(context: Context, userPrefs: UserPreferences) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        sessionLock.withLock {
            store(context).edit().putBoolean("signed_in", false).putBoolean("registered", false)
                .remove("active_email").remove("active_station").remove("registered_email").remove("registered_station").remove("last_error").apply()
            val messaging = FirebaseMessaging.getInstance()
            messaging.isAutoInitEnabled = false
            // El backend actual no ofrece baja FCM. Se elimina el token en Firebase;
            // no se envía fcmToken:null ni se depende de un cambio en el servidor.
            withTimeoutOrNull(5_000) {
                try { messaging.deleteToken().awaitTask() }
                catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            store(context).edit().remove("registered_token").apply()
            NotificationManagerCompat.from(context).cancelAll()
            userPrefs.clearUser()
        }
    }
}

class FcmTokenWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = PushRegistration.register(applicationContext)
}
