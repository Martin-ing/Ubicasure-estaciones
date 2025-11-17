package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.example.proyecto_ubicasure.viewModels.Report
import com.example.proyecto_ubicasure.viewModels.ReportsViewModel
import com.example.proyecto_ubicasure.viewModels.ReportsViewModelFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun ReportsScreen(
    navController: NavController,
    viewModel: ReportsViewModel = viewModel(
        factory = ReportsViewModelFactory(
            UserPreferences(LocalContext.current)
        )
    )
) {
    val reports by viewModel.reports.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    var selectedReport by remember { mutableStateOf<Report?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.fetchReports()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Reportes",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { navController.navigate("report_form") },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFD9D9D9),
                contentColor = Color.Black
            )
        ) {
            Text("Generar nuevo reporte")
        }

        Spacer(modifier = Modifier.height(24.dp))

        when {
            isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            error != null -> {
                Text(
                    text = error ?: "",
                    color = Color.Red,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            reports.isEmpty() -> {
                Text(
                    text = "Aún no hay reportes para mostrar.",
                    color = Color.Gray,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(reports) { report ->
                        ReportCard(report = report, onView = { selectedReport = report })
                    }
                }
            }
        }
    }

    if (selectedReport != null) {
        AlertDialog(
            onDismissRequest = { selectedReport = null },
            confirmButton = {
                TextButton(onClick = { selectedReport = null }) {
                    Text("Cerrar")
                }
            },
            title = { Text("Detalles del reporte") },
            text = {
                Column {
                    Text("Reporte generado por: ${selectedReport!!.memberCode}")
                    Text("Usuario atendido: ${selectedReport!!.userEmail}")
                    Text("Fecha: ${selectedReport!!.createdAt.take(10)}")
                    Text("Hora: ${selectedReport!!.createdAt.substring(11, 19)}")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = selectedReport!!.content,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        )
    }
}

@Composable
fun ReportCard(report: Report, onView: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        border = BorderStroke(1.dp, Color.LightGray)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.Start
        ) {

            Text(
                text = "Usuario atendido:",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Gray
            )
            Text(
                text = report.userEmail,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Fecha:",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Gray
            )
            Text(
                text = report.createdAt.take(10),
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onView,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Ver reporte")
            }
        }
    }
}

