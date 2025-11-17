package com.example.proyecto_ubicasure.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.viewModels.LocationViewModel
import com.example.proyecto_ubicasure.viewModels.MapViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import androidx.compose.ui.platform.LocalContext
import com.example.proyecto_ubicasure.R
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.Alert


@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    navController: NavController,
    locationViewModel: LocationViewModel = viewModel(),
    mapViewModel: MapViewModel = viewModel()
) {
    val currentLocation by locationViewModel.currentLocation.collectAsState()
    val context = LocalContext.current
    val alerts by mapViewModel.alerts.collectAsState()
    val station by UserPreferences(context).station.collectAsState(initial = "")

    val guatemala = LatLng(14.6349, -90.5069)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            currentLocation ?: guatemala,
            16f
        )
    }

    LaunchedEffect(Unit) {
        locationViewModel.fetchCurrentLocation()
    }

    var hasMovedCamera by remember { mutableStateOf(false) }


    LaunchedEffect(currentLocation) {
        if (currentLocation != null && !hasMovedCamera) {
            mapViewModel.loadAlerts(currentLocation)
            cameraPositionState.move(
                CameraUpdateFactory.newLatLngZoom(currentLocation!!, 18f)
            )
            hasMovedCamera = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = true),
            uiSettings = MapUiSettings(zoomControlsEnabled = false)
        ) {
            val warningIcon = remember {
                val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.advertencia)
                val scaledBitmap = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * 0.1f).toInt(),
                    (bitmap.height * 0.1f).toInt(),
                    false
                )
                BitmapDescriptorFactory.fromBitmap(scaledBitmap)
            }
            var showInfo by remember { mutableStateOf(false) }
            var selectedAlert by remember { mutableStateOf<Alert?>(null) }

            alerts.forEach { alert ->
                Marker(
                    state = MarkerState(LatLng(alert.latitude, alert.longitude)),
                    icon = warningIcon,
                    onClick = {
                        selectedAlert = alert
                        showInfo = true
                        true
                    }
                )
            }

            if (showInfo && selectedAlert != null) {
                AlertDialog(
                    onDismissRequest = { showInfo = false },
                    title = { Text("Alerta: ${selectedAlert!!.email}") },
                    text = { Text("Alerta enviada por ${selectedAlert!!.email}") },
                    confirmButton = {
                        Button(onClick = {
                            selectedAlert?.let {
                                mapViewModel.createChat(
                                    sender = station,
                                    receiver = it.email,
                                    navController = navController,
                                    onSuccess = { showInfo = false },
                                    onError = { showInfo = false }
                                )
                            }
                        }) {
                            Text("Iniciar chat")
                        }
                    },
                    dismissButton = {
                        Button(onClick = { showInfo = false }) {
                            Text("Cancelar")
                        }
                    }
                )
            }

        }

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularIconButton(
                icon = Icons.Default.ChatBubble,
                contentDescription = "Chats"
            ) {
                navController.navigate("chat")
            }

            Spacer(modifier = Modifier.height(8.dp))

            CircularIconButton(
                icon = Icons.Default.Add,
                contentDescription = "Acercar"
            ) {
                cameraPositionState.move(CameraUpdateFactory.zoomIn())
            }

            CircularIconButton(
                icon = Icons.Default.Remove,
                contentDescription = "Alejar"
            ) {
                cameraPositionState.move(CameraUpdateFactory.zoomOut())
            }

            Spacer(modifier = Modifier.height(8.dp))

            CircularIconButton(
                icon = Icons.Default.LocationOn,
                contentDescription = "Mi ubicación"
            ) {
                currentLocation?.let {
                    cameraPositionState.move(CameraUpdateFactory.newLatLngZoom(it, 16f))
                }
            }
        }
    }
}

@Composable
fun CircularIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.Gray)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
    }
}
