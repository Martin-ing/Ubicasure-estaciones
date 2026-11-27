package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class CoverageEditorState(
    val loading: Boolean = true, val loaded: Boolean = false, val saving: Boolean = false,
    val saved: Boolean = false, val canEdit: Boolean = false, val station: String = "",
    val rings: List<List<CoveragePoint>> = emptyList(),
    val initialPoints: List<CoveragePoint> = emptyList(),
    val center: CoveragePoint = CoveragePoint(14.6349, -90.5069), val error: String? = null
) {
    val points: List<CoveragePoint> get() = rings.firstOrNull().orEmpty()
    val validation: String? get() = CoverageGeometry.validationMessage(rings)
    val editable: Boolean get() = loaded && canEdit && !saving && !saved
    val canSave: Boolean get() = editable && validation == null
}

class CoverageViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val _state = MutableStateFlow(CoverageEditorState())
    val state: StateFlow<CoverageEditorState> = _state

    init { load() }

    fun load() {
        if (_state.value.saving) return
        viewModelScope.launch {
            _state.value = CoverageEditorState()
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
                val authorization = "Bearer ${session.token}"
                val members = StationBackend.api.sessionMembers(authorization, session.stationId)
                if (!members.isSuccessful) error(responseError(members))
                val role = members.body()?.firstOrNull { it.email == session.email }?.position
                    ?: error("No se pudo verificar tu puesto en la estación.")
                prefs.savePosition(role)
                check(role == "Jefe de Estacion") { "Solo el jefe de estación puede ajustar la cobertura." }
                val response = StationBackend.api.coverage(authorization, session.stationId)
                if (!response.isSuccessful) error(responseError(response))
                val body = response.body() ?: error("No se recibió la cobertura de la estación.")
                check(body.stationId == session.stationId) { "La cobertura recibida corresponde a otra estación." }
                val rings = body.coverage?.let(CoverageGeometry::decode).orEmpty()
                var center = rings.firstOrNull()?.firstOrNull() ?: CoveragePoint(14.6349, -90.5069)
                if (rings.isEmpty() && !body.placeId.isNullOrBlank()) {
                    try {
                        StationBackend.api.placeDetails(body.placeId).body()?.location?.let {
                            if (it.lat.isFinite() && it.lng.isFinite() && it.lat in -90.0..90.0 && it.lng in -180.0..180.0) center = CoveragePoint(it.lat, it.lng)
                        }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { /* El mapa sigue disponible con su centro inicial. */ }
                }
                _state.value = CoverageEditorState(loading = false, loaded = true, canEdit = true,
                    station = body.name ?: session.station, rings = rings, initialPoints = rings.firstOrNull().orEmpty(), center = center)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = _state.value.copy(loading = false, error = e.message ?: "No se pudo cargar la cobertura.") }
        }
    }

    fun addPoint(point: CoveragePoint) {
        val current = _state.value
        if (!current.editable) return
        if (current.rings.sumOf { it.size } >= CoverageGeometry.MAX_VERTICES) {
            _state.value = current.copy(error = "Se alcanzó el máximo de ${CoverageGeometry.MAX_VERTICES} puntos.")
            return
        }
        if (point in current.points) return
        _state.value = current.copy(rings = listOf(current.points + point) + current.rings.drop(1), error = null)
    }

    fun removePoint(index: Int) {
        val current = _state.value
        if (!current.editable || index !in current.points.indices) return
        _state.value = current.copy(rings = listOf(current.points.filterIndexed { i, _ -> i != index }) + current.rings.drop(1), error = null)
    }

    fun undo() { removePoint(_state.value.points.lastIndex) }

    fun clearAll() {
        if (_state.value.editable) _state.value = _state.value.copy(rings = emptyList(), error = null)
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        // Se bloquea antes de lanzar la petición para impedir dos guardados simultáneos.
        _state.value = current.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                val session = prefs.session.first()
                check(session.isSignedIn) { "Vuelve a iniciar sesión para actualizar tu estación." }
                val response = StationBackend.api.updateCoverage("Bearer ${session.token}", session.stationId,
                    UpdateCoverageRequest(CoverageGeometry.encode(current.rings)))
                if (!response.isSuccessful) error(responseError(response))
                check(response.body()?.stationId == session.stationId) { "El servidor no confirmó el guardado de la cobertura." }
                _state.value = _state.value.copy(saving = false, saved = true)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.value = _state.value.copy(saving = false, error = e.message ?: "No se pudo guardar la cobertura.") }
        }
    }
}
