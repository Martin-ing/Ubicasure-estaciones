package com.example.proyecto_ubicasure.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.R
import com.example.proyecto_ubicasure.tracking.TrackingTarget
import com.example.proyecto_ubicasure.tracking.LocationSharingManager
import com.example.proyecto_ubicasure.viewModels.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    navController: NavController,
    locationViewModel: LocationViewModel = viewModel(),
    mapViewModel: MapViewModel = viewModel(),
    initialAlertId: String? = null,
    initialLatitude: Double? = null,
    initialLongitude: Double? = null,
    actionsViewModel: AlertActionsViewModel = viewModel()
) {
    val context = LocalContext.current
    val prefs = remember(context) { UserPreferences(context.applicationContext) }
    val station by prefs.station.collectAsState(initial = "")
    val currentLocation by locationViewModel.currentLocation.collectAsState()
    val alerts by mapViewModel.alerts.collectAsState()
    val loading by mapViewModel.loading.collectAsState()
    val error by mapViewModel.error.collectAsState()
    val trackingState by LocationSharingManager.state.collectAsState()
    val notificationCenter = remember(initialLatitude, initialLongitude) {
        if (initialLatitude != null && initialLongitude != null) LatLng(initialLatitude, initialLongitude) else null
    }
    var useNotificationCenter by remember(initialAlertId, initialLatitude, initialLongitude) { mutableStateOf(notificationCenter != null) }
    val searchCenter = if (useNotificationCenter) notificationCenter else currentLocation
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) locationViewModel.fetchCurrentLocation()
    }
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(notificationCenter ?: LatLng(14.6349, -90.5069), 16f)
    }
    var hasMoved by remember(notificationCenter) { mutableStateOf(notificationCenter != null) }
    var selectedCluster by remember { mutableStateOf<AlertCluster?>(null) }
    var selectedAlert by remember { mutableStateOf<Alert?>(null) }
    var openedNotification by remember(initialAlertId) { mutableStateOf(false) }
    var showLegend by remember { mutableStateOf(false) }
    var chatError by remember { mutableStateOf<String?>(null) }
    var offerAlertId by rememberSaveable { mutableStateOf<String?>(null) }
    var offerUserEmail by rememberSaveable { mutableStateOf("") }

    RefreshAlertsWhenVisible {
        hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) locationViewModel.fetchCurrentLocation()
        mapViewModel.loadAlerts(searchCenter)
    }
    LaunchedEffect(searchCenter) {
        searchCenter?.let {
            mapViewModel.loadAlerts(it)
            if (!hasMoved) { camera.move(CameraUpdateFactory.newLatLngZoom(it, 16f)); hasMoved = true }
        }
    }
    LaunchedEffect(notificationCenter) {
        notificationCenter?.let { camera.move(CameraUpdateFactory.newLatLngZoom(it, 16f)) }
    }
    LaunchedEffect(alerts, initialAlertId) {
        if (!openedNotification && initialAlertId != null) {
            alerts.flatMap { it.alerts }.firstOrNull { it.alertId == initialAlertId }?.let {
                selectedAlert = it
                openedNotification = true
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = camera,
            properties = MapProperties(isMyLocationEnabled = hasPermission),
            uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false)) {
            alerts.forEach { cluster ->
                key(cluster.stableKey) {
                    val drawableRes = alertMarkerDrawable(context, cluster.hasReliableAlert)
                    val icon = remember(context, drawableRes, cluster.alerts.size) {
                        createAlertMarker(context, drawableRes, cluster.alerts.size)
                    }
                    val state = remember(cluster.latitude, cluster.longitude) { MarkerState(LatLng(cluster.latitude, cluster.longitude)) }
                    Marker(state = state, icon = icon,
                        title = if (cluster.hasReliableAlert) "Alerta normal" else "Alerta de confiabilidad baja",
                        snippet = if (cluster.isGrouped) "${cluster.alerts.size} alertas agrupadas" else "Toca para ver el detalle", onClick = {
                        if (cluster.isGrouped) selectedCluster = cluster else selectedAlert = cluster.alerts.first()
                        true
                    })
                }
            }
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Surface(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 16.dp, end = 80.dp),
                shape = RoundedCornerShape(8.dp), shadowElevation = 3.dp) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Alertas: ${alerts.sumOf { it.alerts.size }}", fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { showLegend = true }) { Icon(Icons.Default.Info, "Iconos del mapa") }
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp, bottom = if (trackingState.target != null) 280.dp else 128.dp)
                .fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularIconButton(Icons.Default.ArrowBack, "Volver") { navController.popBackStack() }
                CircularIconButton(Icons.Default.Settings, "Configuración") { navController.navigate("settings") }
                CircularIconButton(Icons.Default.ChatBubble, "Chats") { navController.navigate("chat") }
                CircularIconButton(Icons.Default.Refresh, "Actualizar alertas") { mapViewModel.loadAlerts(searchCenter) }
                CircularIconButton(Icons.Default.Add, "Acercar") { camera.move(CameraUpdateFactory.zoomIn()) }
                CircularIconButton(Icons.Default.Remove, "Alejar") { camera.move(CameraUpdateFactory.zoomOut()) }
                CircularIconButton(Icons.Default.MyLocation, "Mi ubicación") {
                    useNotificationCenter = false
                    hasMoved = false
                    if (!hasPermission) launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    else {
                        locationViewModel.fetchCurrentLocation()
                        currentLocation?.let { camera.move(CameraUpdateFactory.newLatLngZoom(it, 16f)) }
                    }
                }
            }
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.TopCenter).padding(top = 18.dp).size(28.dp))
            val status = chatError ?: error ?: if (searchCenter == null) "Activa la ubicación para cargar las alertas cercanas." else null
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                status?.let {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(it)
                            TextButton(onClick = {
                                chatError = null
                                if (!hasPermission && searchCenter == null) launcher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                else mapViewModel.loadAlerts(searchCenter)
                            }) { Text("Reintentar") }
                        }
                    }
                }
                TrackingControls(
                    offeredAlert = offerAlertId?.let { TrackingTarget(it, offerUserEmail) },
                    onOfferHandled = { offerAlertId = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    selectedCluster?.let { cluster ->
        AlertDialog(onDismissRequest = { selectedCluster = null }, title = { Text("Alertas relacionadas (${cluster.alerts.size})") },
            text = {
                LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(cluster.alerts) { index, alert ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Alerta ${index + 1}: ${alert.email}", fontWeight = FontWeight.SemiBold)
                                AlertLevelBadge(alert.level)
                                Text("Confiabilidad: ${alert.reliability}%")
                                TextButton(onClick = { selectedCluster = null; selectedAlert = alert }) { Text("Ver detalle") }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { selectedCluster = null }) { Text("Cerrar") } })
    }
    selectedAlert?.let { original ->
        val fresh = alerts.flatMap { it.alerts }.firstOrNull { original.alertId != null && it.alertId == original.alertId } ?: original
        AlertDetailsDialog(fresh, station, actionsViewModel,
            onDismiss = { selectedAlert = null; actionsViewModel.clear() },
            onAttendanceUpdated = {
                mapViewModel.updateAttendance(fresh.alertId, it)
                selectedAlert = null
                offerUserEmail = fresh.email
                offerAlertId = fresh.alertId
            },
            onShareLocation = {
                selectedAlert = null
                offerUserEmail = fresh.email
                offerAlertId = fresh.alertId
            },
            onStartChat = {
                mapViewModel.createChat(station, fresh.email, navController,
                    onSuccess = { selectedAlert = null; actionsViewModel.clear() }, onError = { chatError = it; selectedAlert = null })
            })
    }
    if (showLegend) AlertDialog(onDismissRequest = { showLegend = false }, title = { Text("Iconos del mapa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(alertMarkerDrawable(context, true)), contentDescription = null, modifier = Modifier.size(36.dp))
                    Text("Alerta normal: confiabilidad del 100 %.", modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(alertMarkerDrawable(context, false)), contentDescription = null, modifier = Modifier.size(36.dp))
                    Text("Alerta de confiabilidad baja: menor al 100 %.", modifier = Modifier.weight(1f))
                }
                Text("En los grupos se usa el icono normal si al menos una alerta tiene 100 % de confiabilidad. El número pequeño indica cuántas alertas contiene el grupo.")
                Text("El nivel de escalamiento se muestra en el detalle cuando está disponible.")
            }
        }, confirmButton = { TextButton(onClick = { showLegend = false }) { Text("Cerrar") } })
}

@SuppressLint("DiscouragedApi")
private fun alertMarkerDrawable(context: Context, reliable: Boolean): Int {
    val name = if (reliable) "advertencia" else "advertencia_baja"
    val original = context.resources.getIdentifier(name, "drawable", context.packageName)
    return if (original != 0) original else if (reliable) {
        R.drawable.advertencia
    } else {
        R.drawable.advertencia_baja
    }
}

private fun createAlertMarker(context: Context, drawableRes: Int, alertCount: Int): BitmapDescriptor {
    val density = context.resources.displayMetrics.density
    val grouped = alertCount > 1
    val size = ((if (grouped) 60 else 44) * density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val drawable = requireNotNull(ContextCompat.getDrawable(context, drawableRes)).mutate()
    val available = size * 0.88f
    val ratio = drawable.intrinsicWidth.coerceAtLeast(1).toFloat() / drawable.intrinsicHeight.coerceAtLeast(1)
    val width = (if (ratio >= 1f) available else available * ratio).toInt().coerceAtLeast(1)
    val height = (if (ratio >= 1f) available / ratio else available).toInt().coerceAtLeast(1)
    val left = (size - width) / 2
    val top = (size - height) / 2
    drawable.setBounds(left, top, left + width, top + height)
    drawable.draw(canvas)
    if (grouped) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(size * 0.79f, size * 0.23f, size * 0.21f, paint)
        paint.color = android.graphics.Color.rgb(86, 51, 141)
        canvas.drawCircle(size * 0.79f, size * 0.23f, size * 0.18f, paint)
        paint.color = android.graphics.Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * 0.19f
        paint.isFakeBoldText = true
        val label = if (alertCount > 99) "99+" else alertCount.toString()
        canvas.drawText(label, size * 0.79f, size * 0.23f - (paint.descent() + paint.ascent()) / 2, paint)
    }
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

@Composable
fun CircularIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) {
        Icon(icon, contentDescription, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
    }
}
