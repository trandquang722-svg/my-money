package vn.mymoney.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import vn.mymoney.R

@Immutable
data class FlowColors(val income: Color, val expense: Color)

val LocalFlowColors = staticCompositionLocalOf { FlowColors(Color.Unspecified, Color.Unspecified) }

private val Light = lightColorScheme(
    primary = Color(0xFF0E3B31), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E8E0), onPrimaryContainer = Color(0xFF0E3B31),
    secondary = Color(0xFF0E3B31), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E8E0), onSecondaryContainer = Color(0xFF0E3B31),
    background = Color(0xFFF4F7F6), onBackground = Color(0xFF10201C),
    surface = Color(0xFFF4F7F6), onSurface = Color(0xFF10201C), onSurfaceVariant = Color(0xFF4F615B),
    surfaceContainer = Color(0xFFE9EFED), surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerHighest = Color(0xFFDFE7E4),
    outline = Color(0xFF75877F), outlineVariant = Color(0xFFCFD9D5),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8FE0C2), onPrimary = Color(0xFF06251D),
    primaryContainer = Color(0xFF1C4438), onPrimaryContainer = Color(0xFFCDEFE2),
    secondary = Color(0xFF8FE0C2), onSecondary = Color(0xFF06251D),
    secondaryContainer = Color(0xFF1C4438), onSecondaryContainer = Color(0xFFCDEFE2),
    background = Color(0xFF0B1311), onBackground = Color(0xFFE6EEEB),
    surface = Color(0xFF0B1311), onSurface = Color(0xFFE6EEEB), onSurfaceVariant = Color(0xFFA3B5AE),
    surfaceContainer = Color(0xFF14201C), surfaceContainerHigh = Color(0xFF1A2824), surfaceContainerHighest = Color(0xFF24342F),
    outline = Color(0xFF7D9088), outlineVariant = Color(0xFF2B3B36),
)

private val Family = FontFamily(
    Font(R.font.be_vietnam_pro_regular), Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
)
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displayMedium = style(42, 52, FontWeight.SemiBold), headlineSmall = style(24, 32, FontWeight.SemiBold),
    titleLarge = style(20, 28, FontWeight.SemiBold), titleMedium = style(16, 24, FontWeight.SemiBold), titleSmall = style(14, 20, FontWeight.Medium),
    bodyLarge = style(16, 24), bodyMedium = style(14, 21), bodySmall = style(13, 19),
    labelLarge = style(15, 21, FontWeight.Medium), labelMedium = style(13, 18, FontWeight.Medium), labelSmall = style(12, 16),
)

@Composable
fun MoneyTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val flow = if (dark) FlowColors(Color(0xFF5FD9AE), Color(0xFFFF9A80)) else FlowColors(Color(0xFF08795A), Color(0xFFBE3F28))
    CompositionLocalProvider(LocalFlowColors provides flow) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
