package ru.xrfoxyxr.journal_mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ==================================================
// Цветовая схема тёмной темы
// ==================================================

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = Color(0xFF51272D),
    onPrimaryContainer = Color(0xFFFFADB3),

    secondary = DarkTextSecondary,
    onSecondary = DarkBackground,
    secondaryContainer = Color(0xFF30323A),
    onSecondaryContainer = DarkTextPrimary,

    tertiary = DarkPrimary,
    onTertiary = DarkOnPrimary,
    tertiaryContainer = Color(0xFF51272D),
    onTertiaryContainer = Color(0xFFFFADB3),

    background = DarkBackground,
    onBackground = DarkTextPrimary,

    surface = DarkSurface,
    onSurface = DarkTextPrimary,

    surfaceVariant = Color(0xFF30323A),
    onSurfaceVariant = DarkTextSecondary,

    surfaceContainerLowest = Color(0xFF101115),
    surfaceContainerLow = Color(0xFF1B1C21),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF292B33),
    surfaceContainerHighest = Color(0xFF30323A),

    surfaceDim = DarkBackground,
    surfaceBright = Color(0xFF383A43),
    surfaceTint = DarkPrimary,

    outline = Color(0xFF858793),
    outlineVariant = DarkOutline,

    error = DarkGradeDebtText,
    onError = DarkGradeDebtBackground,
    errorContainer = DarkGradeDebtBackground,
    onErrorContainer = DarkGradeDebtText,

    inverseSurface = LightSurface,
    inverseOnSurface = LightTextPrimary,
    inversePrimary = LightPrimary,

    scrim = Color.Black
)

// ==================================================
// Цветовая схема светлой темы
// ==================================================

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = Color(0xFFFCE4E7),
    onPrimaryContainer = Color(0xFF801F2D),

    secondary = LightTextSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E8ED),
    onSecondaryContainer = LightTextPrimary,

    tertiary = LightPrimary,
    onTertiary = LightOnPrimary,
    tertiaryContainer = Color(0xFFFCE4E7),
    onTertiaryContainer = Color(0xFF801F2D),

    background = LightBackground,
    onBackground = LightTextPrimary,

    surface = LightSurface,
    onSurface = LightTextPrimary,

    surfaceVariant = Color(0xFFE7E8ED),
    onSurfaceVariant = LightTextSecondary,

    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F8FA),
    surfaceContainer = Color(0xFFF0F0F3),
    surfaceContainerHigh = Color(0xFFE9E9ED),
    surfaceContainerHighest = Color(0xFFE2E3E8),

    surfaceDim = Color(0xFFDADCE2),
    surfaceBright = LightSurface,
    surfaceTint = LightPrimary,

    outline = Color(0xFF777984),
    outlineVariant = LightOutline,

    error = LightGradeDebtText,
    onError = Color.White,
    errorContainer = LightGradeDebtBackground,
    onErrorContainer = LightGradeDebtText,

    inverseSurface = DarkSurface,
    inverseOnSurface = DarkTextPrimary,
    inversePrimary = DarkPrimary,

    scrim = Color.Black
)

// ==================================================
// Модели цветов оценок
// ==================================================

data class GradeColors(
    val background: Color,
    val content: Color
)

data class JournalGradeColors(
    val debt: GradeColors,
    val pending: GradeColors,
    val transferred: GradeColors,
    val changed: GradeColors
)

// ==================================================
// Цвета оценок для тёмной темы
// ==================================================

private val DarkGradeColors = JournalGradeColors(
    debt = GradeColors(
        background = DarkGradeDebtBackground,
        content = DarkGradeDebtText
    ),

    pending = GradeColors(
        background = DarkGradePendingBackground,
        content = DarkGradePendingText
    ),

    transferred = GradeColors(
        background = DarkGradeTransferredBackground,
        content = DarkGradeTransferredText
    ),

    changed = GradeColors(
        background = DarkGradeChangedBackground,
        content = DarkGradeChangedText
    )
)

// ==================================================
// Цвета оценок для светлой темы
// ==================================================

private val LightGradeColors = JournalGradeColors(
    debt = GradeColors(
        background = LightGradeDebtBackground,
        content = LightGradeDebtText
    ),

    pending = GradeColors(
        background = LightGradePendingBackground,
        content = LightGradePendingText
    ),

    transferred = GradeColors(
        background = LightGradeTransferredBackground,
        content = LightGradeTransferredText
    ),

    changed = GradeColors(
        background = LightGradeChangedBackground,
        content = LightGradeChangedText
    )
)

// ==================================================
// Предоставление дополнительных цветов интерфейсу
// ==================================================

private val LocalJournalGradeColors = staticCompositionLocalOf {
    LightGradeColors
}

object JournalTheme {

    val gradeColors: JournalGradeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalJournalGradeColors.current
}

// ==================================================
// Основная тема приложения
// ==================================================

@Composable
fun Journal_mobileTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        DarkColorScheme
    } else {
        LightColorScheme
    }

    val gradeColors = if (darkTheme) {
        DarkGradeColors
    } else {
        LightGradeColors
    }

    CompositionLocalProvider(
        LocalJournalGradeColors provides gradeColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}