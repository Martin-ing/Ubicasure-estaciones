package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.maps.model.LatLng
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.proyecto_ubicasure.viewModels.HomeViewModel
import com.example.proyecto_ubicasure.viewModels.LocationViewModel
import com.example.proyecto_ubicasure.login.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    navController: NavController,
    homeViewModel: HomeViewModel = viewModel(),
    userPrefs: UserPreferences = UserPreferences(LocalContext.current)
) {
    val locationViewModel: LocationViewModel = viewModel()
    val context = LocalContext.current
    val currentLocation by locationViewModel.currentLocation.collectAsState()
    val alertCount by homeViewModel.alertCount.collectAsState()

    // Estado de position desde DataStore
    val position by userPrefs.position.collectAsState(initial = "")

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        locationViewModel.fetchCurrentLocation()
    }

    LaunchedEffect(currentLocation) {
        homeViewModel.loadNearbyAlerts(currentLocation)
    }

    Scaffold(
        topBar = { UbicasureTopAppBar(navController, userPrefs) },
        containerColor = Color(0xFFF2F2F2)
    ) { paddingValues ->
        MainContent(
            modifier = Modifier.padding(paddingValues),
            navController = navController,
            currentLocation = currentLocation,
            alertCount = alertCount,
            locationViewModel = locationViewModel,
            isAdmin = position == "Jefe de Estacion"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UbicasureTopAppBar(
    navController: NavController,
    userPrefs: UserPreferences = UserPreferences(LocalContext.current)
) {
    val scope = rememberCoroutineScope()

    TopAppBar(
        title = {
            Text(
                text = "Ubicasure",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )
        },
        actions = {
            IconButton(
                onClick = {
                    scope.launch {
                        userPrefs.clearUser()
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Logout,
                    contentDescription = "Cerrar sesión",
                    tint = Color.Red,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        modifier = Modifier.height(72.dp)
    )
}

@Composable
fun MainContent(
    modifier: Modifier = Modifier,
    navController: NavController,
    currentLocation: LatLng?,
    alertCount: Int?,
    locationViewModel: LocationViewModel,
    isAdmin: Boolean,
    userPrefs: UserPreferences = UserPreferences(LocalContext.current) // 🔹 para leer station
) {
    val context = LocalContext.current
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val station by userPrefs.station.collectAsState(initial = "")

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocationPermission = granted
        if (granted) {
            locationViewModel.fetchCurrentLocation()
            navController.navigate("map")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppButton(text = "Ver chats", onClick = { navController.navigate("chat") })

        Spacer(modifier = Modifier.height(16.dp))

        AppButton(
            text = "Administrar miembros",
            onClick = { navController.navigate("members") },
            enabled = isAdmin
        )

        if (station.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Estación actual: $station",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.DarkGray
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        AlertSection(alertCount = alertCount)

        Spacer(modifier = Modifier.weight(1f))

        AppButton(
            text = "Ver mapa",
            onClick = {
                if (hasLocationPermission) {
                    locationViewModel.fetchCurrentLocation()
                    navController.navigate("map")
                } else {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }
        )
    }
}


@Composable
fun AppButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFE0E0E0),
            contentColor = Color.Black,
            disabledContainerColor = Color(0xFFE0E0E0).copy(alpha = 0.5f),
            disabledContentColor = Color.Gray.copy(alpha = 0.8f)
        )
    ) {
        Text(text = text, fontSize = 16.sp)
    }
}

@Composable
fun AlertSection(alertCount: Int?) {
    if (alertCount == null) {
        // 🔹 Mientras cargan las alertas
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = Color(0xFFE53935),
                strokeWidth = 4.dp,
                modifier = Modifier.size(50.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Cargando alertas...",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray
            )
        }
    } else {
        val (icon, color, message) = if (alertCount > 0) {
            Triple(
                Icons.Filled.Warning,
                Color(0xFFE53935),
                "Tienes $alertCount alertas"
            )
        } else {
            Triple(
                Icons.Filled.CheckCircle,
                Color.DarkGray,
                "No tienes alertas"
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Estado de alertas",
                tint = color,
                modifier = Modifier.size(80.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}
