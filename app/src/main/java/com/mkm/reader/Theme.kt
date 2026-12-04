package com.mkm.reader

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

class PaperTheme(val name: String, val bg: Color, val fg: Color)

val Papers = listOf(
    PaperTheme("Paper", Color(0xFFFFFFFF), Color(0xFF1C1B1F)),
    PaperTheme("Sepia", Color(0xFFF4ECD8), Color(0xFF433422)),
    PaperTheme("Mist", Color(0xFFDDE3EA), Color(0xFF1F2933)),
    PaperTheme("Night", Color(0xFF1C1C24), Color(0xFFD9D9E0)),
    PaperTheme("Black", Color(0xFF000000), Color(0xFFB8B8BE))
)

val Fonts = listOf(
    "Serif" to "serif",
    "Sans" to "sans-serif",
    "Mono" to "monospace",
    "Handwritten" to "cursive",
    "Condensed" to "sans-serif-condensed"
)

val AccentColors = listOf(
    Color(0xFF6C4DD8), Color(0xFF00897B), Color(0xFFE2572B),
    Color(0xFF1E6FD9), Color(0xFFD81B76), Color(0xFF2E9E4F)
)
val AccentNames = listOf("Violet", "Teal", "Sunset", "Ocean", "Rose", "Forest")

fun Color.hex(): String = String.format("#%06X", 0xFFFFFF and toArgb())
fun Color.rgba(alpha: Float): String =
    "rgba(${(red * 255).toInt()},${(green * 255).toInt()},${(blue * 255).toInt()},$alpha)"

@Composable
fun MkmTheme(content: @Composable () -> Unit) {
    val s = Services.settings
    val dark = when (s.themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val a = AccentColors[s.accent]
    val scheme = if (dark) darkColorScheme(
        primary = lerp(a, Color.White, 0.35f), onPrimary = Color(0xFF101014),
        primaryContainer = lerp(a, Color.Black, 0.45f), onPrimaryContainer = Color.White,
        secondary = lerp(a, Color.White, 0.2f), secondaryContainer = lerp(a, Color.Black, 0.55f),
        onSecondaryContainer = Color.White, tertiary = Color(0xFFFF6E9C),
        background = Color(0xFF101014), onBackground = Color(0xFFE8E8EE),
        surface = Color(0xFF17171C), onSurface = Color(0xFFE8E8EE),
        surfaceVariant = Color(0xFF25252C), onSurfaceVariant = Color(0xFFB4B4BE),
        outline = Color(0xFF55555F)
    ) else lightColorScheme(
        primary = a, onPrimary = Color.White,
        primaryContainer = lerp(a, Color.White, 0.85f), onPrimaryContainer = lerp(a, Color.Black, 0.5f),
        secondary = a, secondaryContainer = lerp(a, Color.White, 0.86f),
        onSecondaryContainer = lerp(a, Color.Black, 0.5f), tertiary = Color(0xFFD81B76),
        background = Color(0xFFF6F5FA), onBackground = Color(0xFF1B1B1F),
        surface = Color.White, onSurface = Color(0xFF1B1B1F),
        surfaceVariant = Color(0xFFECEAF3), onSurfaceVariant = Color(0xFF55555F),
        outline = Color(0xFFB8B8C4)
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as Activity).window
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = false
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}

@Composable
fun heroBrush(): Brush {
    val a = AccentColors[Services.settings.accent]
    return Brush.linearGradient(listOf(lerp(a, Color.Black, 0.12f), lerp(a, Color(0xFFFF4081), 0.38f)))
}

@Composable
fun HeroHeader(
    title: String, subtitle: String, icon: ImageVector,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(heroBrush())
    ) {
        Column(Modifier.statusBarsPadding().padding(24.dp, 16.dp, 24.dp, 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, null, tint = Color.White) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            content?.invoke(this)
        }
    }
}
