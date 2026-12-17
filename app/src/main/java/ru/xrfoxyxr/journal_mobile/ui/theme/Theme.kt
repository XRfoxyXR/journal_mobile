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

    // Основные акцентные цвета

    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,

    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,


    // Вторичные акцентные цвета

    secondary = DarkTextSecondary,
    onSecondary = DarkBackground,

    secondaryContainer = DarkSurfaceHover,
    onSecondaryContainer = DarkTextPrimary,


    // Дополнительные акцентные цвета

    tertiary = DarkInfo,
    onTertiary = DarkBackground,

    tertiaryContainer = DarkInfoBackground,
    onTertiaryContainer = DarkTextPrimary,


    // Основной фон приложения

    background = DarkBackground,
    onBackground = DarkTextPrimary,


    // Поверхности компонентов

    surface = DarkSurface,
    onSurface = DarkTextPrimary,

    surfaceVariant = DarkSurfaceHover,
    onSurfaceVariant = DarkTextSecondary,


    // Уровни поверхностей Material Design

    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceSecondary,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHover,
    surfaceContainerHighest = DarkOutline,

    surfaceDim = DarkBackground,
    surfaceBright = DarkOutline,
    surfaceTint = DarkPrimary,


    // Границы и разделители

    outline = DarkTextMuted,
    outlineVariant = DarkOutline,


    // Ошибки и предупреждения

    error = DarkDanger,
    onError = DarkDangerBackground,

    errorContainer = DarkDangerBackground,
    onErrorContainer = DarkDanger,


    // Инверсные цвета

    inverseSurface = LightSurface,
    inverseOnSurface = LightTextPrimary,
    inversePrimary = LightPrimary,


    // Затемнение фонового содержимого

    scrim = Color.Black
)


// ==================================================
// Цветовая схема светлой темы
// ==================================================

private val LightColorScheme = lightColorScheme(

    // Основные акцентные цвета

    primary = LightPrimary,
    onPrimary = LightOnPrimary,

    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,


    // Вторичные акцентные цвета

    secondary = LightTextSecondary,
    onSecondary = Color.White,

    secondaryContainer = LightSurfaceHover,
    onSecondaryContainer = LightTextPrimary,


    // Дополнительные акцентные цвета

    tertiary = LightInfo,
    onTertiary = Color.White,

    tertiaryContainer = LightInfoBackground,
    onTertiaryContainer = LightInfo,


    // Основной фон приложения

    background = LightBackground,
    onBackground = LightTextPrimary,


    // Поверхности компонентов

    surface = LightSurface,
    onSurface = LightTextPrimary,

    surfaceVariant = LightSurfaceHover,
    onSurfaceVariant = LightTextSecondary,


    // Уровни поверхностей Material Design

    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceSecondary,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceHover,
    surfaceContainerHighest = LightOutline,

    surfaceDim = LightSurfaceHover,
    surfaceBright = LightSurface,
    surfaceTint = LightPrimary,


    // Границы и разделители

    outline = LightTextMuted,
    outlineVariant = LightOutline,


    // Ошибки и предупреждения

    error = LightDanger,
    onError = Color.White,

    errorContainer = LightDangerBackground,
    onErrorContainer = LightDanger,


    // Инверсные цвета

    inverseSurface = DarkSurface,
    inverseOnSurface = DarkTextPrimary,
    inversePrimary = DarkPrimary,


    // Затемнение фонового содержимого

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

private val LocalJournalGradeColors =
    staticCompositionLocalOf {
        LightGradeColors
    }


// ==================================================
// Доступ к специализированной палитре Journal
// ==================================================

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

    // Выбор основной цветовой схемы

    val colorScheme = if (darkTheme) {
        DarkColorScheme
    } else {
        LightColorScheme
    }


    // Выбор специализированных цветов оценок

    val gradeColors = if (darkTheme) {
        DarkGradeColors
    } else {
        LightGradeColors
    }


    // Предоставление цветовой схемы компонентам приложения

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