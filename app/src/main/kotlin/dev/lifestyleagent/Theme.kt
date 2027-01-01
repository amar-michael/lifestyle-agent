package dev.lifestyleagent

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Night blue from the hologram's family. The hologram and the logo sit in it as darker windows. */
internal val NightColors = darkColorScheme(
    primary = HoloLight, onPrimary = Color(0xFF00222E),
    primaryContainer = Color(0xFF0F3E54), onPrimaryContainer = Color(0xFFC4F1FF),
    secondary = Color(0xFF9CCBE0), onSecondary = Color(0xFF05293A),
    secondaryContainer = Color(0xFF1D4358), onSecondaryContainer = Color(0xFFD0EBF7),
    tertiary = HoloGold, onTertiary = Color(0xFF3A2600),
    tertiaryContainer = Color(0xFF4A3814), onTertiaryContainer = Color(0xFFFFE3B3),
    background = Color(0xFF0D1E2F), onBackground = Color(0xFFE8F1F7),
    surface = Color(0xFF0D1E2F), onSurface = Color(0xFFE8F1F7),
    surfaceVariant = Color(0xFF20374B), onSurfaceVariant = Color(0xFFAFC2D0),
    surfaceContainerLowest = HoloNight, surfaceContainerLow = Color(0xFF122638),
    surfaceContainer = Color(0xFF172D41), surfaceContainerHigh = Color(0xFF1C344A), surfaceContainerHighest = Color(0xFF233D54),
    outline = Color(0xFF7891A3), outlineVariant = Color(0xFF2E475B),
)

/** Draw behind the system bars, with light icons on them. */
internal fun ComponentActivity.nightEdges() {
    val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(bars, bars)
}
