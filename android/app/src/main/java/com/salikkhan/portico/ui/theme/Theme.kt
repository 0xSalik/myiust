package com.salikkhan.portico.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Portico's design language, taken from the stageshow kit.
 *
 * One neutral family for every surface, five inks and one accent. The accent is
 * spent on the thing being acted on; status colours only where status is the
 * subject. Depth comes from a surface step, not from a border on every box, and
 * on dark from a lighter surface rather than a shadow.
 */
@Immutable
data class StageColors(
    val canvas: Color,
    val surface: Color,
    val raised: Color,
    val well: Color,
    val textStrong: Color,
    val text: Color,
    val textFaint: Color,
    val icon: Color,
    val iconFaint: Color,
    val line: Color,
    val lineFaint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val successText: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerText: Color,
    val warning: Color,
    val warningSoft: Color,
    val warningText: Color,
    val isDark: Boolean,
)

/** Light: white cards on a warm grey canvas. */
private val LightStage = StageColors(
    canvas = Color(0xFFF6F5F4),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    well = Color(0xFFEFEEEC),
    textStrong = Color(0xFF262628),
    text = Color(0xFF7A7A7D),
    textFaint = Color(0xFF9A9A9D),
    icon = Color(0xFF707074),
    iconFaint = Color(0xFFC4C4C7),
    line = Color(0x0F000000),
    lineFaint = Color(0x0A000000),
    accent = Color(0xFF3B82F6),
    accentSoft = Color(0x1F3B82F6),
    accentText = Color(0xFF3169C9),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF22C55E),
    successSoft = Color(0x1F22C55E),
    successText = Color(0xFF15803D),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x1AEF4444),
    dangerText = Color(0xFFB91C1C),
    warning = Color(0xFFF59E0B),
    warningSoft = Color(0x24F59E0B),
    warningText = Color(0xFFB45309),
    isDark = false,
)

/** Dark: depth from a lighter surface, one lit colour. */
private val DarkStage = StageColors(
    canvas = Color(0xFF111113),
    surface = Color(0xFF1A1A1D),
    raised = Color(0xFF26262A),
    well = Color(0xFF0A0A0B),
    textStrong = Color(0xFFECECEE),
    text = Color(0xFF9D9DA1),
    textFaint = Color(0xFF6C6C70),
    icon = Color(0xFF9A9AA0),
    iconFaint = Color(0xFF4A4A50),
    line = Color(0x14FFFFFF),
    lineFaint = Color(0x0DFFFFFF),
    accent = Color(0xFF3B82F6),
    accentSoft = Color(0x333B82F6),
    accentText = Color(0xFF75A5F9),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF22C55E),
    successSoft = Color(0x2922C55E),
    successText = Color(0xFF4ADE80),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x29EF4444),
    dangerText = Color(0xFFF87171),
    warning = Color(0xFFF59E0B),
    warningSoft = Color(0x2EF59E0B),
    warningText = Color(0xFFFBBF24),
    isDark = true,
)

/**
 * Shape scale. A card pads its inner controls by 6, so the outer radius is the
 * inner radius plus that padding: 16 = 10 + 6.
 */
object StageShape {
    val sm = RoundedCornerShape(6.dp)
    val md = RoundedCornerShape(10.dp)
    val lg = RoundedCornerShape(16.dp)
    val xl = RoundedCornerShape(22.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Spacing. Words keep a 12 inset; a row pads 12; a title sits 4 from its own subtitle. */
object StageSpace {
    val hair: Dp = 1.dp
    val xxs: Dp = 4.dp
    val xs: Dp = 6.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val section: Dp = 28.dp

    /** The inset every screen keeps from the display edge. */
    val gutter: Dp = 16.dp

    /** A list row's own padding. */
    val row: Dp = 12.dp

    /** Inner padding of a card, so nested shapes pad evenly. */
    val cardInner: Dp = 6.dp
}

/** One family, real sizes, hierarchy from spacing and a single weight step. */
object StageType {
    /** The one number a screen lets be big. */
    val display = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
    )
    val title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
    )
    val headline = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    )
    val bodyStrong = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    )
    val label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val caption = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    /** Identifiers and aligned figures only. */
    val figure = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )
}

val LocalStage = staticCompositionLocalOf { LightStage }

/** Read the design tokens anywhere below [PorticoTheme]. */
object Stage {
    val colors: StageColors
        @Composable get() = LocalStage.current
    val space: StageSpace get() = StageSpace
    val shape: StageShape get() = StageShape
    val type: StageType get() = StageType
}

@Composable
fun PorticoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val stage = if (darkTheme) DarkStage else LightStage
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = stage.accent,
            onPrimary = stage.onAccent,
            primaryContainer = stage.accentSoft,
            onPrimaryContainer = stage.accentText,
            secondary = stage.text,
            onSecondary = stage.surface,
            secondaryContainer = stage.well,
            onSecondaryContainer = stage.textStrong,
            tertiary = stage.accentText,
            background = stage.canvas,
            onBackground = stage.textStrong,
            surface = stage.surface,
            onSurface = stage.textStrong,
            surfaceVariant = stage.well,
            onSurfaceVariant = stage.text,
            surfaceContainer = stage.surface,
            surfaceContainerHigh = stage.raised,
            surfaceContainerHighest = stage.raised,
            outline = stage.line,
            outlineVariant = stage.lineFaint,
            error = stage.danger,
            onError = stage.onAccent,
            errorContainer = stage.dangerSoft,
            onErrorContainer = stage.dangerText,
        )
    } else {
        lightColorScheme(
            primary = stage.accent,
            onPrimary = stage.onAccent,
            primaryContainer = stage.accentSoft,
            onPrimaryContainer = stage.accentText,
            secondary = stage.text,
            onSecondary = stage.surface,
            secondaryContainer = stage.well,
            onSecondaryContainer = stage.textStrong,
            tertiary = stage.accentText,
            background = stage.canvas,
            onBackground = stage.textStrong,
            surface = stage.surface,
            onSurface = stage.textStrong,
            surfaceVariant = stage.well,
            onSurfaceVariant = stage.text,
            surfaceContainer = stage.surface,
            surfaceContainerHigh = stage.raised,
            surfaceContainerHighest = stage.raised,
            outline = stage.line,
            outlineVariant = stage.lineFaint,
            error = stage.danger,
            onError = stage.onAccent,
            errorContainer = stage.dangerSoft,
            onErrorContainer = stage.dangerText,
        )
    }

    CompositionLocalProvider(LocalStage provides stage) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                headlineMedium = StageType.headline,
                titleLarge = StageType.headline,
                titleMedium = StageType.title,
                titleSmall = StageType.bodyStrong,
                bodyLarge = StageType.body,
                bodyMedium = StageType.body,
                bodySmall = StageType.caption,
                labelLarge = StageType.bodyStrong,
                labelMedium = StageType.label,
                labelSmall = StageType.caption,
            ),
            shapes = Shapes(
                extraSmall = StageShape.sm,
                small = StageShape.md,
                medium = StageShape.md,
                large = StageShape.lg,
                extraLarge = StageShape.xl,
            ),
            content = content,
        )
    }
}
