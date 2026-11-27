package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences

@Composable
fun StationAdministrationScreen(navController: NavController) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val position by prefs.position.collectAsState(initial = "")
    val station by prefs.station.collectAsState(initial = "")
    val canManage = position == "Jefe de Estacion"
    Scaffold(topBar = { StationPageHeader("Ajustes de la estación", onBack = { navController.popBackStack() }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (station.isNotBlank()) Text(station, style = MaterialTheme.typography.titleMedium)
            StationActionButton("Administrar miembros", Icons.Default.Group,
                onClick = { navController.navigate("members") }, enabled = canManage)
            StationActionButton("Ajustar cobertura", Icons.Default.Map,
                onClick = { navController.navigate("station_coverage") }, enabled = canManage,
                supportingText = "Define el área de tu estación en el mapa")
            if (!canManage) Text("Estos ajustes están disponibles para el jefe de estación.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
