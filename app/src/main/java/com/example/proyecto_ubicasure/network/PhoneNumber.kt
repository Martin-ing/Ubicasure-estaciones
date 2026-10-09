package com.example.proyecto_ubicasure.network

fun normalizeGuatemalaPhone(value: String): String? {
    val compact = value.trim().replace(Regex("[\\s()\\-]"), "")
    val local = when {
        compact.matches(Regex("\\d{8}")) -> compact
        compact.matches(Regex("\\+502\\d{8}")) -> compact.removePrefix("+502")
        compact.matches(Regex("502\\d{8}")) -> compact.removePrefix("502")
        else -> return null
    }
    return "+502$local"
}
