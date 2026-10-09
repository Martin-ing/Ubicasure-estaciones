package com.example.proyecto_ubicasure.viewModels

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject

data class IncidentAnalysis(val incidentDetected: Boolean?, val incidentType: String? = null)

data class Alert(
    val email: String,
    val latitude: Double,
    val longitude: Double,
    val reliability: Int,
    val distanceInKm: Double = 0.0,
    val alertId: String? = null,
    val level: Int? = null,
    val images: List<String> = emptyList(),
    val analysis: List<IncidentAnalysis> = emptyList(),
    val attendingStations: List<String> = emptyList(),
    val createdAt: String? = null
)

data class AlertCluster(val alerts: List<Alert>) {
    val isGrouped: Boolean get() = alerts.size > 1
    val hasReliableAlert: Boolean get() = alerts.any { it.reliability == 100 }
    val latitude: Double get() = alerts.map { it.latitude }.average()
    val longitude: Double get() = alerts.map { it.longitude }.average()
    val highestKnownLevel: Int? get() = alerts.mapNotNull { it.level }.maxOrNull()
    val stableKey: String get() = alerts.joinToString("|") { it.alertId ?: "${it.email}:${it.latitude}:${it.longitude}" }
}

fun alertLevelLabel(level: Int?): String = when (level) {
    0 -> "Nivel 0 · Alerta normal"
    1 -> "Nivel 1 · Notificación push"
    2 -> "Nivel 2 · IA y aviso Telegram"
    3 -> "Nivel 3 · Escalamiento por SMS"
    else -> "Nivel no informado"
}

private fun JsonObject.text(name: String): String? = get(name)?.let {
    if (it.isJsonPrimitive) runCatching { it.asString }.getOrNull() else null
}

private fun unpackJson(element: JsonElement?, gson: Gson): JsonElement? {
    if (element == null || element.isJsonNull) return null
    if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
        return runCatching { gson.fromJson(element.asString, JsonElement::class.java) }.getOrNull()
    }
    return element
}

private fun stringArray(element: JsonElement?, gson: Gson): List<String> {
    val value = unpackJson(element, gson) ?: return emptyList()
    if (!value.isJsonArray) return emptyList()
    return value.asJsonArray.mapNotNull {
        if (it.isJsonPrimitive && it.asJsonPrimitive.isString) it.asString.takeIf(String::isNotBlank) else null
    }
}

fun parseIncidentAnalysis(element: JsonElement?): IncidentAnalysis {
    if (element == null || !element.isJsonObject) return IncidentAnalysis(null)
    val obj = element.asJsonObject
    val incident = obj.get("incident_detected")?.let {
        if (!it.isJsonPrimitive) null else when (runCatching { it.asString }.getOrNull()) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }
    return IncidentAnalysis(incident, obj.text("incident_type"))
}

private fun parseAlert(element: JsonElement, gson: Gson): Alert? {
    if (!element.isJsonObject) return null
    val obj = element.asJsonObject
    val email = obj.text("email")?.takeIf(String::isNotBlank) ?: return null
    val lat = obj.text("latitude")?.toDoubleOrNull() ?: return null
    val lon = obj.text("longitude")?.toDoubleOrNull() ?: return null
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    val analysisValue = unpackJson(obj.get("analysis"), gson)
    val analysis = when {
        analysisValue == null -> emptyList()
        analysisValue.isJsonArray -> analysisValue.asJsonArray.map(::parseIncidentAnalysis)
        analysisValue.isJsonObject -> listOf(parseIncidentAnalysis(analysisValue))
        else -> emptyList()
    }
    val level = (obj.text("alertLevel") ?: obj.text("level"))?.toIntOrNull()?.takeIf { it in 0..3 }
    return Alert(
        email = email,
        latitude = lat,
        longitude = lon,
        reliability = (obj.text("reliability")?.toDoubleOrNull()?.toInt() ?: 0).coerceIn(0, 100),
        distanceInKm = obj.text("distanceInKm")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: 0.0,
        alertId = obj.text("alertId")?.takeIf(String::isNotBlank),
        level = level,
        images = stringArray(obj.get("images"), gson),
        analysis = analysis,
        attendingStations = stringArray(obj.get("attendingStations"), gson),
        createdAt = obj.text("fechaCreacion")
    )
}

/** Acepta objetos individuales y arreglos agrupados, además de columnas JSON serializadas de MySQL. */
fun parseAlertClusters(json: JsonElement, gson: Gson = Gson()): List<AlertCluster> {
    require(json.isJsonArray) { "El servidor devolvió un formato de alertas inesperado." }
    return json.asJsonArray.mapNotNull { element ->
        val alerts = if (element.isJsonArray) element.asJsonArray.mapNotNull { parseAlert(it, gson) }
            else listOfNotNull(parseAlert(element, gson))
        if (alerts.isEmpty()) null else AlertCluster(alerts)
    }
}

fun parseAttendingStations(json: JsonElement): List<String> {
    require(json.isJsonObject && json.asJsonObject.has("attendingStations")) {
        "El servidor no confirmó la atención de la alerta."
    }
    return stringArray(json.asJsonObject.get("attendingStations"), Gson())
}
