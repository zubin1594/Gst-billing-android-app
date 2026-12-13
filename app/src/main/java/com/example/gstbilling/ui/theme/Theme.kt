package com.example.gstbilling.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gstbilling.R

// Modern Neumorphic CRM Palette (Soft sculpted surfaces + crisp readable typography)
val PrimaryBlue = Color(0xFF4F46E5)        // Indigo 600
val PrimaryBlueDark = Color(0xFF3730A3)    // Indigo 800
val PrimaryBlueLight = Color(0xFF6366F1)   // Indigo 500
val PrimaryContainerLight = Color(0xFFE0E7FF)
val PrimaryContainerDark = Color(0xFF312E81)

val AccentCyan = Color(0xFF0EA5E9)
val AccentViolet = Color(0xFF8B5CF6)

// Neumorphic Soft UI Tones
val LightBg = Color(0xFFE9EEF5)            // Soft matte base for extruded cards
val LightSurface = Color(0xFFEDF2F8)       // Extruded Neumorphic surface
val LightSurfaceVariant = Color(0xFFDEE5F0)
val LightBorder = Color(0xFFD1DCED)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)

val DarkBg = Color(0xFF131822)             // Deep matte dark base
val DarkSurface = Color(0xFF1B2230)        // Extruded dark slate
val DarkSurfaceVariant = Color(0xFF232C3E)
val DarkBorder = Color(0xFF2C374D)
val DarkTextPrimary = Color(0xFFF8FAFC)    // Crisp pure light text
val DarkTextSecondary = Color(0xFFA0AEC0)

// Semantic Accounting & CRM Status Colors
val StatusPaid = Color(0xFF059669)
val StatusPaidDark = Color(0xFF34D399)
val StatusUnpaid = Color(0xFFD97706)
val StatusPartial = Color(0xFF7C3AED)
val StatusOverdue = Color(0xFFDC2626)
val StatusOverdueDark = Color(0xFFF87171)
val StatusCancelled = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = PrimaryBlueDark,
    secondary = AccentCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0369A1),
    tertiary = StatusPaid,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFCBD5E1),
    error = StatusOverdue,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val DarkColors = darkColorScheme(
    primary = PrimaryBlueLight,
    onPrimary = Color.White,                // Fix: Pure white font on primary in dark mode
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color.White,              // Fix: Pure white font on secondary in dark mode
    secondaryContainer = Color(0xFF0C4A6E),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = StatusPaidDark,
    onTertiary = Color.White,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,            // Fix: Crisp high-contrast white in dark mode
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,   // Fix: Clearly readable secondary text
    outline = DarkBorder,
    outlineVariant = Color(0xFF334155),
    error = StatusOverdueDark,
    onError = Color.White,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA)
)

// Bundled Google Sans Font Family
val GoogleSansFontFamily = FontFamily(
    Font(R.font.google_sans, FontWeight.Normal),
    Font(R.font.google_sans, FontWeight.Medium),
    Font(R.font.google_sans, FontWeight.SemiBold),
    Font(R.font.google_sans, FontWeight.Bold)
)

val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = GoogleSansFontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GstBillingTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
