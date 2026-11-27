package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.proyecto_ubicasure.viewModels.reliabilityLabel

@Composable
fun UserReliabilityBadge(value: Int?) {
    val label = reliabilityLabel(value)
    val colors = MaterialTheme.colorScheme
    val accent = when (label) {
        "Baja" -> colors.error
        "Media" -> colors.tertiary
        "Alta" -> colors.primary
        "Muy alta" -> colors.primary
        else -> colors.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.12f)) {
        Text("Confiabilidad: $label", modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}
