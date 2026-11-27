package com.example.proyecto_ubicasure.network

import kotlin.math.abs

data class CoveragePoint(val latitude: Double, val longitude: Double)
data class CoveragePolygon(val type: String = "Polygon", val coordinates: List<List<List<Double>>>)
data class UpdateCoverageRequest(val coverage: CoveragePolygon)
data class StationCoverageResponse(
    val stationId: Long, val name: String? = null, val placeId: String? = null,
    val coverage: CoveragePolygon? = null, val message: String? = null
)
data class StationPlaceDetails(val location: StationPlaceLocation? = null)
data class StationPlaceLocation(val lat: Double, val lng: Double)

/** El borrador usa anillos abiertos. GeoJSON repite el primer punto y envía longitud primero. */
object CoverageGeometry {
    const val MAX_VERTICES = 500
    private const val EPS = 1e-12

    fun decode(polygon: CoveragePolygon): List<List<CoveragePoint>> {
        require(polygon.type == "Polygon" && polygon.coordinates.isNotEmpty()) { "La cobertura recibida no es un polígono." }
        return polygon.coordinates.map { ring ->
            require(ring.size >= 4 && ring.all { it.size == 2 }) { "La cobertura recibida tiene puntos inválidos." }
            val points = ring.map { CoveragePoint(it[1], it[0]) }
            require(points.first() == points.last()) { "El polígono recibido no está cerrado." }
            points.dropLast(1)
        }.also { rings -> require(validationMessage(rings) == null) { validationMessage(rings).orEmpty() } }
    }

    fun encode(rings: List<List<CoveragePoint>>): CoveragePolygon {
        require(validationMessage(rings) == null) { validationMessage(rings).orEmpty() }
        return CoveragePolygon(coordinates = rings.map { ring ->
            (ring + ring.first()).map { listOf(it.longitude, it.latitude) }
        })
    }

    fun validationMessage(rings: List<List<CoveragePoint>>): String? {
        if (rings.isEmpty() || rings.first().size < 3) return "Coloca al menos 3 puntos para definir la cobertura."
        if (rings.sumOf { it.size } > MAX_VERTICES) return "La cobertura admite hasta $MAX_VERTICES puntos."
        for (ring in rings) {
            if (ring.size < 3 || ring.distinct().size != ring.size) return "Usa al menos 3 puntos distintos y evita repetirlos."
            if (ring.any { !it.latitude.isFinite() || !it.longitude.isFinite() || it.latitude !in -90.0..90.0 || it.longitude <= -180.0 || it.longitude > 180.0 }) {
                return "Hay coordenadas fuera del rango permitido."
            }
            for (i in ring.indices) {
                val a = ring[i]
                val b = ring[(i + 1) % ring.size]
                val c = ring[(i + 2) % ring.size]
                if (abs(cross(a, b, c)) <= EPS && dotAt(b, a, c) > EPS) return "El contorno no puede volver sobre un borde."
                for (j in i + 1 until ring.size) {
                    if (j == i + 1 || i == 0 && j == ring.lastIndex) continue
                    if (intersects(a, b, ring[j], ring[(j + 1) % ring.size])) return "Los bordes del polígono no deben cruzarse."
                }
            }
            val origin = ring.first()
            val twiceArea = ring.indices.sumOf { i -> cross(origin, ring[i], ring[(i + 1) % ring.size]) }
            if (abs(twiceArea) <= EPS) return "Los puntos deben encerrar un área, no formar una línea."
        }
        // Se conservan los huecos que pueda contener una cobertura guardada.
        for (i in 1 until rings.size) {
            if (!inside(rings[i].first(), rings.first()) || ringsIntersect(rings.first(), rings[i])) {
                return "Los huecos deben quedar dentro de la cobertura."
            }
            for (j in 1 until i) {
                if (ringsIntersect(rings[i], rings[j]) || inside(rings[i].first(), rings[j]) || inside(rings[j].first(), rings[i])) {
                    return "Los huecos de la cobertura no deben superponerse."
                }
            }
        }
        return null
    }

    private fun cross(a: CoveragePoint, b: CoveragePoint, c: CoveragePoint): Double =
        (b.longitude - a.longitude) * (c.latitude - a.latitude) - (b.latitude - a.latitude) * (c.longitude - a.longitude)

    private fun dotAt(origin: CoveragePoint, a: CoveragePoint, b: CoveragePoint): Double =
        (a.longitude - origin.longitude) * (b.longitude - origin.longitude) + (a.latitude - origin.latitude) * (b.latitude - origin.latitude)

    private fun onSegment(a: CoveragePoint, b: CoveragePoint, p: CoveragePoint): Boolean =
        abs(cross(a, b, p)) <= EPS && p.longitude in minOf(a.longitude, b.longitude) - EPS..maxOf(a.longitude, b.longitude) + EPS &&
            p.latitude in minOf(a.latitude, b.latitude) - EPS..maxOf(a.latitude, b.latitude) + EPS

    private fun intersects(a: CoveragePoint, b: CoveragePoint, c: CoveragePoint, d: CoveragePoint): Boolean {
        val ac = cross(a, b, c)
        val ad = cross(a, b, d)
        val ca = cross(c, d, a)
        val cb = cross(c, d, b)
        return ((ac > EPS && ad < -EPS || ac < -EPS && ad > EPS) &&
            (ca > EPS && cb < -EPS || ca < -EPS && cb > EPS)) ||
            onSegment(a, b, c) || onSegment(a, b, d) || onSegment(c, d, a) || onSegment(c, d, b)
    }

    private fun ringsIntersect(a: List<CoveragePoint>, b: List<CoveragePoint>): Boolean = a.indices.any { i ->
        b.indices.any { j -> intersects(a[i], a[(i + 1) % a.size], b[j], b[(j + 1) % b.size]) }
    }

    private fun inside(point: CoveragePoint, ring: List<CoveragePoint>): Boolean {
        var inside = false
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            if ((a.latitude > point.latitude) != (b.latitude > point.latitude) &&
                point.longitude < (b.longitude - a.longitude) * (point.latitude - a.latitude) / (b.latitude - a.latitude) + a.longitude) inside = !inside
        }
        return inside
    }
}
