package com.example.proyecto_ubicasure.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.proyecto_ubicasure.MainActivity
import com.example.proyecto_ubicasure.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class AlertDestination(val alertId: String?, val latitude: Double?, val longitude: Double?) {
    companion object {
        fun fromIntent(intent: Intent?): AlertDestination? {
            intent ?: return null
            val id = intent.extras?.get("alertId")?.toString()?.takeIf { it.isNotBlank() }
            val lat = intent.extras?.get("latitude")?.toString()?.toDoubleOrNull()?.takeIf { it.isFinite() && it in -90.0..90.0 }
            val lon = intent.extras?.get("longitude")?.toString()?.toDoubleOrNull()?.takeIf { it.isFinite() && it in -180.0..180.0 }
            return if (id != null || (lat != null && lon != null)) AlertDestination(id, lat, lon) else null
        }
    }
}

object AlertRefreshEvents {
    private val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes = events.asSharedFlow()
    fun notifyChange() { events.tryEmit(Unit) }
}

object AlertNotifications {
    const val CHANNEL_ID = "ubicasure_alerts"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Alertas de emergencia", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Avisos de alertas cercanas a la estación"
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun show(context: Context, message: RemoteMessage) {
        createChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val id = message.data["alertId"] ?: message.messageId ?: System.currentTimeMillis().toString()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            message.data.forEach { (key, value) -> putExtra(key, value) }
        }
        val pendingIntent = PendingIntent.getActivity(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_alert)
            .setContentTitle(message.notification?.title ?: "Alerta cercana")
            .setContentText(message.notification?.body ?: "Revisa las alertas de tu estación.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
    }
}

class StationMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // La tarea persistente obtiene el token vigente y el JWT desde sus almacenes.
        PushRegistration.onNewToken(this)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (!PushRegistration.isSignedIn(this)) return
        AlertRefreshEvents.notifyChange()
        AlertNotifications.show(this, message)
    }

    override fun onDeletedMessages() {
        AlertRefreshEvents.notifyChange()
    }
}
