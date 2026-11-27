package com.example.proyecto_ubicasure.viewModels

fun reliabilityLabel(value: Int?): String = when {
    value == null -> "No disponible"
    value.coerceIn(0, 100) < 25 -> "Baja"
    value.coerceIn(0, 100) < 50 -> "Media"
    value.coerceIn(0, 100) < 75 -> "Alta"
    else -> "Muy alta"
}

fun usesRedAlertMarker(value: Int): Boolean = value.coerceIn(0, 100) >= 25
