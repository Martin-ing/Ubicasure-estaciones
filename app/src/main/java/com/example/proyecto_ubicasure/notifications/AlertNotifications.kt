package com.example.proyecto_ubicasure.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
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

    fun notificationsEnabled(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun channelEnabled(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)?.importance?.let { it > NotificationManager.IMPORTANCE_NONE } == true

    @Suppress("DEPRECATION")
    fun receiverEnabled(context: Context): Boolean = runCatching {
        val component = ComponentName(context, StationMessagingService::class.java)
        val info = context.packageManager.getServiceInfo(component, 0)
        info.enabled && context.packageManager.resolveService(
            Intent("com.google.firebase.MESSAGING_EVENT").setPackage(context.packageName), 0
        )?.serviceInfo?.name == component.className
    }.getOrDefault(false)

    fun show(context: Context, message: RemoteMessage) {
        createChannel(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Log.w("UbicasurePush", "event=display_blocked_by_permission")
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled() || !channelEnabled(context)) {
            Log.w("UbicasurePush", "event=display_blocked_by_settings")
            return
        }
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
        Log.i("UbicasurePush", "event=notification_posted")
    }
}

class StationMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // La tarea persistente obtiene el token vigente y el JWT desde sus almacenes.
        PushRegistration.onNewToken(this)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (!PushRegistration.isSignedIn(this)) return
        Log.i("UbicasurePush", "event=foreground_message_received")
        if (message.data["kind"] != "push_test") AlertRefreshEvents.notifyChange()
        AlertNotifications.show(this, message)
    }

    override fun onDeletedMessages() {
        AlertRefreshEvents.notifyChange()
    }
}
