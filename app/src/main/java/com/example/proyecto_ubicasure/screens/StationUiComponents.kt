package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Solo se aplica a inicio, mapa y ajustes. Los chats conservan su tema.
@Composable
fun StationScreenTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Color(0xFFD0BCFF), onPrimary = Color(0xFF291444),
            primaryContainer = Color(0xFF56338D), onPrimaryContainer = Color.White,
            secondary = Color(0xFFCCC2DC), tertiary = Color(0xFFEFB8C8)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF56338D), onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE4F7), onPrimaryContainer = Color(0xFF2B1845),
            secondary = Color(0xFF625B71), tertiary = Color(0xFF7D5260)
        )
    }
    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography, content = content)
}

@Composable
fun StationPageHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding()
            .padding(start = if (onBack == null) 20.dp else 8.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, enabled = enabled) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
            }
        }
        Text(title, modifier = Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (onSettings != null) {
            Spacer(Modifier.width(12.dp))
            CircularIconButton(Icons.Default.Settings, "Configuración", onSettings)
        }
    }
}

@Composable
fun StationActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
    destructive: Boolean = false
) {
    val accent = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 68.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, when {
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            destructive -> accent
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        }),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = if (destructive) accent else MaterialTheme.colorScheme.onBackground
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) accent else LocalContentColor.current,
            modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            supportingText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun StationSectionCard(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
            }
            content()
        }
    }
}
