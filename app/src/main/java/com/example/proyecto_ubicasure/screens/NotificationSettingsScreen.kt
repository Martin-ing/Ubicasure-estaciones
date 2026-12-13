package com.example.proyecto_ubicasure.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.notifications.PushRegistration
import com.example.proyecto_ubicasure.notifications.AlertNotifications
import com.example.proyecto_ubicasure.viewModels.NotificationSettingsViewModel
import com.example.proyecto_ubicasure.viewModels.PushDiagnosticsViewModel
import com.example.proyecto_ubicasure.viewModels.TelegramSettingsViewModel

@Composable
fun NotificationSettingsScreen(
    navController: NavController,
    model: NotificationSettingsViewModel = viewModel(),
    telegramModel: TelegramSettingsViewModel = viewModel(),
    pushModel: PushDiagnosticsViewModel = viewModel()
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val savedPhone by prefs.phone.collectAsState(initial = "")
    val state by model.state.collectAsState()
    val telegram by telegramModel.state.collectAsState()
    val pushTest by pushModel.state.collectAsState()
    var phone by remember { mutableStateOf("") }
    var edited by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(AlertNotifications.notificationsEnabled(context)) }
    var channelEnabled by remember { mutableStateOf(AlertNotifications.channelEnabled(context)) }
    var receiverEnabled by remember { mutableStateOf(AlertNotifications.receiverEnabled(context)) }
    var registered by remember { mutableStateOf(PushRegistration.isRegistered(context)) }
    var registrationError by remember { mutableStateOf(PushRegistration.lastError(context)) }
    val work by WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(PushRegistration.WORK_NAME).collectAsState(initial = emptyList())
    val pending = work.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
    fun refreshPushState() {
        enabled = AlertNotifications.notificationsEnabled(context)
        channelEnabled = AlertNotifications.channelEnabled(context)
        receiverEnabled = AlertNotifications.receiverEnabled(context)
        registered = PushRegistration.isRegistered(context)
        registrationError = PushRegistration.lastError(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshPushState()
        if (enabled) PushRegistration.enqueue(context)
    }
    LaunchedEffect(work) { refreshPushState() }
    LaunchedEffect(savedPhone) { if (!edited) phone = savedPhone }
    RefreshAlertsWhenVisible {
        AlertNotifications.createChannel(context)
        refreshPushState()
    }
    LaunchedEffect(telegram.linkToOpen) {
        telegram.linkToOpen?.let { link ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                telegramModel.onLinkOpened()
            } catch (_: android.content.ActivityNotFoundException) {
                telegramModel.onLinkOpened("Instala Telegram o un navegador y vuelve a abrir el enlace.")
            }
        }
    }

    Scaffold(
        topBar = { StationPageHeader("Notificaciones y canales", onBack = { navController.popBackStack() }) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text("Configura los medios por los que recibes las alertas de tu estación.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            StationSectionCard("Avisos push", Icons.Default.Notifications) {
                Text("Recibe avisos en este teléfono para las alertas de niveles 1, 2 y 3.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when {
                    !enabled -> "Las notificaciones están desactivadas en Android."
                    !channelEnabled -> "El canal de alertas está desactivado en Android."
                    !receiverEnabled -> "Esta instalación no tiene habilitado el receptor de avisos. Actualiza la configuración de la app."
                    pending -> "Activando los avisos en este dispositivo…"
                    registered -> "Este dispositivo está registrado para recibir avisos."
                    else -> "Este dispositivo todavía no está registrado para recibir avisos."
                }, fontWeight = FontWeight.Medium)
                registrationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = {
                        if (!enabled && Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else if (enabled) PushRegistration.enqueue(context)
                        else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    },
                    enabled = !pushTest.testing && (!enabled || !pending),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp)
                ) {
                    Text(when {
                        !enabled -> "Activar notificaciones"
                        pending -> "Activando avisos…"
                        else -> "Actualizar avisos"
                    })
                }
                TextButton(onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, AlertNotifications.CHANNEL_ID)
                    else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                }, modifier = Modifier.fillMaxWidth()) { Text("Revisar canal de alertas en Android") }
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }, modifier = Modifier.fillMaxWidth()) { Text("Revisar permisos de notificación de la app") }
                OutlinedButton(onClick = pushModel::testNotification,
                    enabled = enabled && channelEnabled && receiverEnabled && registered && !pending && !pushTest.testing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (pushTest.testing) "Enviando prueba..." else "Probar aviso push")
                }
                pushTest.message?.let { Text(it) }
                pushTest.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("La prueba se envía solo a este teléfono y no genera una alerta de emergencia.", style = MaterialTheme.typography.bodySmall)
            }

            StationSectionCard("Telegram", Icons.Default.Send) {
                Text("Recibe los avisos de niveles 2 y 3. Estos se suman al aviso push.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when {
                    telegram.creatingLink -> "Preparando el enlace…"
                    telegram.linked == true -> "Tu cuenta de Telegram ya está vinculada."
                    telegram.linkPending -> "Completa la vinculación en Telegram y espera la confirmación del bot."
                    else -> "Vincula tu cuenta con el bot de Ubicasure."
                }, fontWeight = FontWeight.Medium)
                telegram.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (telegram.linked != true) {
                    Button(
                        onClick = { telegramModel.createLink() }, enabled = !telegram.creatingLink,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(when {
                            telegram.creatingLink -> "Preparando enlace…"
                            telegram.linkPending -> "Generar nuevo enlace"
                            else -> "Vincular Telegram"
                        })
                    }
                    if (telegram.link != null) {
                        OutlinedButton(
                            onClick = { telegramModel.reopenLink() }, enabled = !telegram.creatingLink,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp)
                        ) { Text("Abrir Telegram de nuevo") }
                    }
                    Text("Abre el enlace y pulsa Iniciar en Telegram. El enlace vence en 30 minutos; generar otro invalida el anterior.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            StationSectionCard("Teléfono para SMS", Icons.Default.Phone) {
                Text("Los avisos de nivel 3 se envían al teléfono guardado en tu cuenta de miembro.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it; edited = true },
                    label = { Text("Teléfono") }, placeholder = { Text("+502 12345678") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), enabled = !state.saving
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.saved) Text("Teléfono guardado.", color = MaterialTheme.colorScheme.primary)
                Button(
                    onClick = { model.savePhone(phone) }, enabled = !state.saving && phone.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(8.dp)
                ) { Text(if (state.saving) "Guardando…" else "Guardar teléfono") }
            }

            Text("Canales según el nivel", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Nivel 0: sin aviso externo.\nNivel 1: push.\nNivel 2: push y Telegram.\nNivel 3: push, Telegram y SMS.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
