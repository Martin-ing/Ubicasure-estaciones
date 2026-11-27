package com.example.proyecto_ubicasure.screens

import android.widget.Toast
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.network.CoveragePoint
import com.example.proyecto_ubicasure.viewModels.CoverageViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.*

private fun CoveragePoint.asLatLng() = LatLng(latitude, longitude)

private fun coverageVertexIcon(density: Float): BitmapDescriptor {
    val size = (24 * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(center, center, size * 0.46f, paint)
    paint.color = android.graphics.Color.rgb(86, 51, 141)
    canvas.drawCircle(center, center, size * 0.34f, paint)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

@Composable
fun CoverageEditorScreen(navController: NavController, model: CoverageViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    var mapLoaded by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density
    // La factoría de Maps ya está inicializada cuando el mapa termina de cargar.
    val vertexIcon = remember(mapLoaded, density) { if (mapLoaded) coverageVertexIcon(density) else null }
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(14.6349, -90.5069), 13f)
    }
    // El botón de volver y el gesto del sistema descartan el ViewModel de esta pantalla.
    // Una petición de guardado ya enviada debe terminar antes de salir.
    BackHandler(enabled = state.saving) { }
    LaunchedEffect(state.saved) {
        if (state.saved) {
            Toast.makeText(context, "Cobertura guardada", Toast.LENGTH_SHORT).show()
            navController.popBackStack()
        }
    }
    LaunchedEffect(mapLoaded, state.loaded, state.initialPoints) {
        if (mapLoaded && state.loaded) {
            if (state.initialPoints.size >= 3) {
                val bounds = LatLngBounds.builder().apply { state.initialPoints.forEach { include(it.asLatLng()) } }.build()
                camera.move(CameraUpdateFactory.newLatLngBounds(bounds, 70))
            } else camera.move(CameraUpdateFactory.newLatLngZoom(state.center.asLatLng(), 14f))
        }
    }
    Scaffold(
        topBar = { StationPageHeader("Ajustar cobertura", onBack = { navController.popBackStack() }, enabled = !state.saving) },
        bottomBar = {
            Surface(shadowElevation = 5.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.loaded) {
                        Text("${state.points.size} puntos en el contorno", style = MaterialTheme.typography.labelLarge)
                        state.validation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (!state.loading && !state.loaded) {
                        OutlinedButton(onClick = model::load, modifier = Modifier.fillMaxWidth()) { Text("Reintentar carga") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = model::undo, enabled = state.editable && state.points.isNotEmpty(), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Undo, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Deshacer")
                        }
                        OutlinedButton(onClick = model::clearAll, enabled = state.editable && state.rings.any { it.isNotEmpty() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Borrar todo")
                        }
                    }
                    Button(onClick = model::save, enabled = state.canSave, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                        if (state.saving) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (state.saving) "Guardando..." else "Guardar polígono")
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.station.isNotBlank()) Text(state.station, style = MaterialTheme.typography.titleSmall)
                Text("Toca el mapa para agregar puntos en orden. Toca un punto para quitarlo.", style = MaterialTheme.typography.bodySmall)
                Text("Los cambios se aplican al guardar. Regresar descarta el dibujo.", style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val color = MaterialTheme.colorScheme.primary
                GoogleMap(
                    modifier = Modifier.fillMaxSize(), cameraPositionState = camera,
                    uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false),
                    onMapLoaded = { mapLoaded = true },
                    onMapClick = { model.addPoint(CoveragePoint(it.latitude, it.longitude)) }
                ) {
                    val points = state.points.map { it.asLatLng() }
                    if (points.size >= 3) {
                        Polygon(points = points, holes = state.rings.drop(1).map { ring -> ring.map { it.asLatLng() } },
                            fillColor = color.copy(alpha = 0.2f), strokeColor = color, strokeWidth = 5f)
                    } else if (points.size == 2) Polyline(points = points, color = color, width = 5f)
                    if (vertexIcon != null) state.points.forEachIndexed { index, point ->
                        key(index, point) {
                            val marker = remember(point) { MarkerState(position = point.asLatLng()) }
                            Marker(state = marker, icon = vertexIcon, anchor = Offset(0.5f, 0.5f), zIndex = 2f,
                                title = "Punto ${index + 1}", snippet = "Toca para quitar",
                                onClick = { model.removePoint(index); true })
                        }
                    }
                }
                Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularIconButton(Icons.Default.Add, "Acercar") { camera.move(CameraUpdateFactory.zoomIn()) }
                    CircularIconButton(Icons.Default.Remove, "Alejar") { camera.move(CameraUpdateFactory.zoomOut()) }
                }
                if (state.loading || state.saving) {
                    Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(8.dp), shadowElevation = 3.dp) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            Text(if (state.saving) "Guardando cobertura..." else "Cargando cobertura...")
                        }
                    }
                }
            }
        }
    }
}
