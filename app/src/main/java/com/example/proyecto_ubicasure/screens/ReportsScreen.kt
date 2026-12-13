package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.Report
import com.example.proyecto_ubicasure.viewModels.ReportsViewModel
import com.example.proyecto_ubicasure.viewModels.ReportsViewModelFactory
import com.example.proyecto_ubicasure.viewModels.ReportDetailsViewModel
import com.example.proyecto_ubicasure.nav.messagesRoute

@Composable
fun ReportsScreen(navController: NavController,
    viewModel: ReportsViewModel = viewModel(factory = ReportsViewModelFactory(UserPreferences(LocalContext.current))),
    detailsModel: ReportDetailsViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val reports by viewModel.reports.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    var selectedReport by remember { mutableStateOf<Report?>(null) }
    val lifecycle = remember(navController) { navController.getBackStackEntry("reports").lifecycle }
    ChatUpdatesEffect("reports", lifecycle, viewModel::fetchReports, {})

    Scaffold(topBar = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { StationPageHeader("Reportes", onBack = { navController.popBackStack() }) }
            IconButton(onClick = viewModel::fetchReports, enabled = !isLoading,
                modifier = Modifier.statusBarsPadding().padding(end = 12.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar reportes")
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Consulta y registra la atención brindada a los usuarios.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StationActionButton("Generar nuevo reporte", Icons.Default.Add,
                onClick = { navController.navigate("report_form") }, supportingText = "Documenta una atención y evalúa la alerta")
            when {
                isLoading && reports.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                reports.isEmpty() -> StationEmptyState(Icons.Default.Description,
                    if (error == null) "Todavía no hay reportes" else "No pudimos cargar los reportes",
                    error ?: "Los reportes de atención de tu estación aparecerán aquí.",
                    modifier = Modifier.weight(1f), actionLabel = if (error != null) "Reintentar" else null,
                    onAction = if (error != null) viewModel::fetchReports else null)
                else -> {
                    if (isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (error != null) StationInlineError(error.orEmpty(), viewModel::fetchReports)
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(reports, key = { it.reportId }) { report ->
                            ReportCard(report, onView = { selectedReport = report })
                        }
                    }
                }
            }
        }
    }
    selectedReport?.let { report ->
        ReportDetailsDialog(report, detailsModel, onDismiss = { selectedReport = null }, onConversation = { conversation ->
            selectedReport = null
            navController.navigate(messagesRoute(conversation.chatId, conversation.station, conversation.userEmail,
                conversation.userName.orEmpty(), conversation.anchorAt, conversation.anchorSource)) { launchSingleTop = true }
        })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportCard(report: Report, onView: () -> Unit) {
    OutlinedCard(onClick = onView, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Default.Description, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(13.dp).size(24.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Reporte #${report.reportId}", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Text(report.createdAt.take(10), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (report.combinedId != null) {
                StationDetailRow("Incidente atendido", reportGroupLabel(report.alertCount, report.userCount))
            } else StationDetailRow("Usuario del reporte anterior", report.userEmail)
            Text(report.content, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ver reporte", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.End))
        }
    }
}
