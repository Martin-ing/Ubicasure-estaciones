package com.example.proyecto_ubicasure.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.ReportFormViewModel

@Composable
fun ReportFormScreen(navController: NavController) {
    val context = LocalContext.current
    val userPrefs = remember(context) { UserPreferences(context.applicationContext) }
    val model: ReportFormViewModel = viewModel(factory = viewModelFactory {
        initializer { ReportFormViewModel(userPrefs) }
    })
    val session by userPrefs.session.collectAsState(initial = null)
    val state by model.state.collectAsState()
    var selectedAlertId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAlertPicker by remember { mutableStateOf(false) }
    val candidate = state.candidates.firstOrNull { it.alertId == selectedAlertId }
    LaunchedEffect(Unit) { model.loadCandidates() }
    var content by rememberSaveable { mutableStateOf("") }
    var isTruthful by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val busy = state.isLoading || state.successMessage != null
    BackHandler(enabled = busy) { }
    LaunchedEffect(state.successMessage) {
        state.successMessage?.let {
            snackbarHostState.showSnackbar(it)
            navController.popBackStack()
        }
    }

    Scaffold(topBar = { StationPageHeader("Nuevo reporte", onBack = { navController.popBackStack() }, enabled = !busy) },
        snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("Registra la atención realizada y verifica la alerta del usuario.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StationSectionCard("Atención realizada", Icons.Default.Description) {
                OutlinedButton(onClick = { showAlertPicker = true }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (candidate != null) "Cambiar alerta seleccionada" else "Seleccionar alerta atendida")
                }
                if (state.loadingCandidates) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.candidatesError?.let { StationInlineError(it, model::loadCandidates) }
                if (candidate != null) {
                    StationDetailRow("Usuario atendido", candidate.userName?.takeIf { it.isNotBlank() } ?: candidate.userEmail)
                    StationDetailRow("Correo", candidate.userEmail)
                    Text(if (candidate.hasImages) "La alerta incluye imagen adjunta" else "La alerta no incluye imágenes",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    UserReliabilityBadge(candidate.reliability)
                }
                OutlinedTextField(content, { content = it }, label = { Text("Contenido del reporte") },
                    placeholder = { Text("Describe el incidente y la atención brindada") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp), minLines = 5, maxLines = 8,
                    enabled = !busy, shape = RoundedCornerShape(12.dp))
            }
            StationSectionCard("Verificación de la alerta", Icons.Default.FactCheck) {
                Text("¿La alerta del usuario fue verídica?", style = MaterialTheme.typography.bodyLarge)
                Text("Esta evaluación actualiza la confiabilidad del usuario.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.fillMaxWidth().selectableGroup()) {
                    listOf(true to "Sí, la alerta fue verídica", false to "No, la alerta no fue verídica").forEach { (value, label) ->
                        Row(Modifier.fillMaxWidth().selectable(selected = isTruthful == value,
                            enabled = !busy, role = Role.RadioButton, onClick = { isTruthful = value })
                            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = isTruthful == value, onClick = null, enabled = !busy)
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            state.errorMessage?.let { StationInlineError(it) }
            Button(onClick = {
                val truthful = isTruthful
                if (candidate != null && truthful != null) model.sendReport(candidate, content.trim(), truthful)
            }, enabled = !busy && session?.isSignedIn == true && candidate != null && content.isNotBlank() && isTruthful != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(12.dp)) {
                if (state.isLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary)
                else {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (state.successMessage != null) "Reporte enviado" else "Enviar reporte")
                }
            }
            TextButton(onClick = { navController.popBackStack() }, enabled = !busy,
                modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        }
    }
    if (showAlertPicker) ReportAlertPicker(state.candidates, state.loadingCandidates, state.candidatesError,
        onSelect = { selectedAlertId = it.alertId; showAlertPicker = false },
        onDismiss = { showAlertPicker = false }, onRetry = model::loadCandidates)
}
