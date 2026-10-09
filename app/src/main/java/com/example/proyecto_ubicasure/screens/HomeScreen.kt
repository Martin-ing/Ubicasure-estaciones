package com.example.proyecto_ubicasure.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.HomeViewModel
import com.example.proyecto_ubicasure.viewModels.LocationViewModel

@Composable
fun HomeScreen(
    navController: NavController,
    homeViewModel: HomeViewModel = viewModel(),
    userPrefs: UserPreferences = UserPreferences(LocalContext.current)
) {
    val context = LocalContext.current
    val locationViewModel: LocationViewModel = viewModel()
    val currentLocation by locationViewModel.currentLocation.collectAsState()
    val alertCount by homeViewModel.alertCount.collectAsState()
    val alertError by homeViewModel.error.collectAsState()
    val levelCounts by homeViewModel.levelCounts.collectAsState()
    val position by userPrefs.position.collectAsState(initial = "")
    val station by userPrefs.station.collectAsState(initial = "")
    var hasLocationPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasLocationPermission = granted
        if (granted) locationViewModel.fetchCurrentLocation()
    }
    val requestLocation: () -> Unit = {
        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    RefreshAlertsWhenVisible {
        hasLocationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            locationViewModel.fetchCurrentLocation()
            homeViewModel.loadNearbyAlerts(currentLocation)
        }
    }
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) locationViewModel.fetchCurrentLocation()
    }
    LaunchedEffect(currentLocation, hasLocationPermission) {
        if (hasLocationPermission && currentLocation != null) homeViewModel.loadNearbyAlerts(currentLocation)
    }

    Scaffold(
        topBar = { StationPageHeader("Ubicasure", onSettings = { navController.navigate("settings") }) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Tu estación", style = MaterialTheme.typography.labelLarge)
                        Text(station.ifBlank { "Cargando estación…" }, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        if (position.isNotBlank()) Text(position, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            StationActionButton("Chats", Icons.Default.ChatBubble, onClick = { navController.navigate("chat") })
            StationActionButton("Administrar miembros", Icons.Default.Group,
                onClick = { navController.navigate("members") }, enabled = position == "Jefe de Estacion")
            if (position.isNotBlank() && position != "Jefe de Estacion") {
                Text("La administración de miembros está disponible para el jefe de estación.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StationActionButton("Reportes", Icons.Default.Description, onClick = { navController.navigate("reports") })
            Spacer(Modifier.height(4.dp))

            StationSectionCard("Alertas cercanas", Icons.Default.Warning) {
                when {
                    !hasLocationPermission -> {
                        Text("Activa el acceso a tu ubicación para consultar las alertas de la zona.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = requestLocation, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("Permitir ubicación")
                        }
                    }
                    currentLocation == null -> {
                        Text("Esperando tu ubicación", fontWeight = FontWeight.SemiBold)
                        Text("Comprueba que la ubicación del teléfono esté activada.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { locationViewModel.fetchCurrentLocation() }) { Text("Buscar mi ubicación") }
                    }
                    alertError != null -> {
                        Text(alertError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { homeViewModel.loadNearbyAlerts(currentLocation) }) { Text("Reintentar") }
                    }
                    alertCount == null -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            Text("Buscando alertas…")
                        }
                    }
                    else -> {
                        val count = alertCount ?: 0
                        Text(when (count) {
                            0 -> "Sin alertas cercanas"
                            1 -> "Hay 1 alerta cerca"
                            else -> "Hay $count alertas cerca"
                        }, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text("Consulta el mapa para ver su ubicación y detalle.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (levelCounts.isNotEmpty()) {
                            Text(levelCounts.entries.sortedBy { it.key }.joinToString(" · ") { "Nivel ${it.key}: ${it.value}" },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Button(
                    onClick = {
                        if (hasLocationPermission) {
                            locationViewModel.fetchCurrentLocation()
                            navController.navigate("map")
                        } else requestLocation()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text("Ver mapa", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
