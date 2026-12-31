package com.jeiel85.daddypocket.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jeiel85.daddypocket.R

/**
 * 노랑은 오만 원권의 색이고 '오늘 쓸 수 있는 돈'에만 쓴다. 오늘 몫을 다 쓰면 지폐에서 색이 빠진다.
 * 그 밖의 글과 막대는 먹색 하나로 그리고, 빨강은 넘겨 쓴 돈에만 쓴다. 색 옆에는 늘 글을 둔다.
 */
@Immutable
data class Ink(
    val paper: Color,
    val sheet: Color,
    val ink: Color,
    val soft: Color,
    val line: Color,
    val fill: Color,
    val onInk: Color,
    val note: Color,
    val over: Color,
    val income: Color,
    /** 지폐 위의 글. 밝은 화면에서도 어두운 화면에서도 짙다. */
    val onNote: Color = Color(0xFF1A1811),
)

private val Light = Ink(
    paper = Color(0xFFF1F1EC), sheet = Color(0xFFFFFFFF), ink = Color(0xFF1A1811), soft = Color(0xFF5F5B4D),
    line = Color(0xFFDDDBD0), fill = Color(0xFFE5E3D8), onInk = Color(0xFFFFFFFF),
    note = Color(0xFFF5BF1F), over = Color(0xFFB3261E), income = Color(0xFF1C6B46),
)

private val Dark = Ink(
    paper = Color(0xFF12110D), sheet = Color(0xFF1D1B15), ink = Color(0xFFF1EEE3), soft = Color(0xFFB0AB99),
    line = Color(0xFF353228), fill = Color(0xFF2D2A21), onInk = Color(0xFF12110D),
    note = Color(0xFFE0AE22), over = Color(0xFFF59087), income = Color(0xFF6CC79A),
)

val LocalInk = staticCompositionLocalOf { Light }

private val Sans = FontFamily(Font(R.font.sans_regular, FontWeight.Normal), Font(R.font.sans_bold, FontWeight.Bold))

/** 숫자 폭을 같게 해 금액의 자릿수가 줄마다 맞는다. */
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFeatureSettings = "tnum")

private val Type = Typography(
    displaySmall = style(34, 42, FontWeight.Bold),
    headlineMedium = style(28, 36, FontWeight.Bold),
    headlineSmall = style(23, 31, FontWeight.Bold),
    titleLarge = style(20, 28, FontWeight.Bold),
    titleMedium = style(17, 24, FontWeight.Bold),
    titleSmall = style(15, 21, FontWeight.Bold),
    bodyLarge = style(17, 25),
    bodyMedium = style(15, 22),
    bodySmall = style(13, 19),
    labelLarge = style(16, 22, FontWeight.Bold),
    labelMedium = style(13, 18, FontWeight.Bold),
    labelSmall = style(12, 16, FontWeight.Bold),
)

@Composable
fun PocketTheme(dark: Boolean, content: @Composable () -> Unit) {
    val ink = if (dark) Dark else Light
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink.ink, onPrimary = ink.onInk, primaryContainer = ink.fill, onPrimaryContainer = ink.ink,
        secondary = ink.ink, onSecondary = ink.onInk, secondaryContainer = ink.fill, onSecondaryContainer = ink.ink,
        tertiary = ink.ink, onTertiary = ink.onInk,
        background = ink.paper, onBackground = ink.ink, surface = ink.sheet, onSurface = ink.ink,
        surfaceVariant = ink.fill, onSurfaceVariant = ink.soft, surfaceTint = ink.sheet,
        surfaceContainerLowest = ink.sheet, surfaceContainerLow = ink.sheet, surfaceContainer = ink.sheet,
        surfaceContainerHigh = ink.sheet, surfaceContainerHighest = ink.fill,
        inverseSurface = ink.ink, inverseOnSurface = ink.onInk, inversePrimary = ink.onInk,
        outline = ink.soft, outlineVariant = ink.line, error = ink.over, onError = ink.onInk,
    )
    CompositionLocalProvider(LocalInk provides ink) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}
