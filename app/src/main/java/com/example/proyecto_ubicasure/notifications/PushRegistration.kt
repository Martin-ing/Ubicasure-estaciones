package com.example.proyecto_ubicasure.notifications

import android.content.Context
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

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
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

    fun isRegistered(context: Context): Boolean = store(context).getBoolean("registered", false)

    fun onSessionChanged(context: Context, signedIn: Boolean) {
        store(context).edit().putBoolean("signed_in", signedIn).apply()
        FirebaseMessaging.getInstance().isAutoInitEnabled = signedIn
        if (signedIn) enqueue(context) else WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun onNewToken(context: Context) {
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
            when {
                response.isSuccessful -> {
                    store(context).edit().putString("registered_token", fcmToken).putBoolean("registered", true).apply()
                    ListenableWorker.Result.success()
                }
                response.code() in listOf(408, 429) || response.code() >= 500 -> ListenableWorker.Result.retry()
                else -> {
                    store(context).edit().putBoolean("registered", false).apply()
                    ListenableWorker.Result.failure()
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            ListenableWorker.Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ListenableWorker.Result.retry()
        }
    }

    suspend fun logout(context: Context, userPrefs: UserPreferences) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        sessionLock.withLock {
            store(context).edit().putBoolean("signed_in", false).putBoolean("registered", false).apply()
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
