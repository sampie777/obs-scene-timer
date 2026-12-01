package nl.sajansen.obsscenetimer.themes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import java.awt.Color as AwtColor
import java.awt.Window as AwtWindow
import javax.swing.RootPaneContainer

fun AwtColor.toComposeColor(): Color = Color(red = red, green = green, blue = blue, alpha = alpha)

fun Color.toAwtColor(): AwtColor = AwtColor(
    red.coerceIn(0f, 1f),
    green.coerceIn(0f, 1f),
    blue.coerceIn(0f, 1f),
    alpha.coerceIn(0f, 1f),
)

@Immutable
data class AppThemeColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val textFieldBackground: Color,
    val border: Color,
    val onSurface: Color,
    val mutedText: Color,
    val link: Color,
    val warning: Color,
    val selectionBackground: Color,
    val timerNeutralBackground: Color,
    val timerNeutralForeground: Color,
    val timerApproachingBackground: Color,
    val timerApproachingForeground: Color,
    val timerExceededBackground: Color,
    val timerExceededForeground: Color,
    val notificationAlert: Color,
)

val LocalAppThemeColors = staticCompositionLocalOf {
    buildAppThemeColors(LightTheme(), isDark = false)
}

fun buildAppThemeColors(baseTheme: BaseTheme = Theme.get, isDark: Boolean = Theme.isDark()): AppThemeColors {
    return AppThemeColors(
        isDark = isDark,
        background = baseTheme.BACKGROUND_COLOR.toComposeColor(),
        surface = baseTheme.LIST_BACKGROUND_COLOR.toComposeColor(),
        surfaceVariant = baseTheme.BUTTON_BACKGROUND_COLOR.toComposeColor(),
        textFieldBackground = baseTheme.TEXT_FIELD_BACKGROUND_COLOR.toComposeColor(),
        border = baseTheme.BORDER_COLOR.toComposeColor(),
        onSurface = baseTheme.FONT_COLOR.toComposeColor(),
        mutedText = if (isDark) Color(0xFFA0A0A0) else Color(0xFF666666),
        link = baseTheme.LINK_FONT_COLOR.toComposeColor(),
        warning = baseTheme.WARNING_FONT_COLOR.toComposeColor(),
        selectionBackground = baseTheme.LIST_SELECTION_BACKGROUND_COLOR.toComposeColor(),
        timerNeutralBackground = if (baseTheme === Theme.get) {
            Theme.getTimerDefaultBackgroundColor().toComposeColor()
        } else {
            baseTheme.BACKGROUND_COLOR.toComposeColor()
        },
        timerNeutralForeground = baseTheme.FONT_COLOR.toComposeColor(),
        timerApproachingBackground = if (baseTheme === Theme.get) {
            Theme.getTimerApproachingBackgroundColor().toComposeColor()
        } else {
            baseTheme.TIMER_APPROACHING_BACKGROUND_COLOR.toComposeColor()
        },
        timerApproachingForeground = baseTheme.TIMER_APPROACHING_FONT_COLOR.toComposeColor(),
        timerExceededBackground = if (baseTheme === Theme.get) {
            Theme.getTimerExceededBackgroundColor().toComposeColor()
        } else {
            baseTheme.TIMER_EXCEEDED_BACKGROUND_COLOR.toComposeColor()
        },
        timerExceededForeground = baseTheme.TIMER_EXCEEDED_FONT_COLOR.toComposeColor(),
        notificationAlert = Color(0xFFEAB308),
    )
}

internal fun resolveTheme(themeName: String): BaseTheme {
    if (Theme.get::class.simpleName == themeName) {
        return Theme.get
    }
    return when (themeName) {
        "DarkTheme" -> DarkTheme()
        "LightTheme" -> LightTheme()
        else -> Theme.get
    }
}

@Composable
fun AppTheme(
    themeName: String = Theme.get::class.simpleName ?: "LightTheme",
    content: @Composable () -> Unit,
) {
    val resolvedTheme = resolveTheme(themeName)
    val isDark = resolvedTheme is DarkTheme || themeName == "DarkTheme"
    val appColors = buildAppThemeColors(resolvedTheme, isDark)

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = Color(0xFF6A95EF),
            onPrimary = Color.White,
            secondary = Color(0xFF8AB4F8),
            background = appColors.background,
            onBackground = appColors.onSurface,
            surface = appColors.surface,
            onSurface = appColors.onSurface,
            surfaceVariant = appColors.surfaceVariant,
            onSurfaceVariant = appColors.mutedText,
            outline = appColors.border,
            error = Color(0xFFEF5350),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF195AF4),
            onPrimary = Color.White,
            secondary = Color(0xFF3B82F6),
            background = appColors.background,
            onBackground = appColors.onSurface,
            surface = Color.White,
            onSurface = appColors.onSurface,
            surfaceVariant = appColors.surface,
            onSurfaceVariant = appColors.mutedText,
            outline = appColors.border,
            error = Color(0xFFD32F2F),
        )
    }

    CompositionLocalProvider(LocalAppThemeColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}

internal fun applyWindowThemeBackground(
    window: AwtWindow,
    backgroundColor: AwtColor,
    isDark: Boolean,
) {
    if (window.background != backgroundColor) {
        window.background = backgroundColor
    }
    val rootContainer = window as? RootPaneContainer ?: return
    if (rootContainer.contentPane.background != backgroundColor) {
        rootContainer.contentPane.background = backgroundColor
    }
    rootContainer.contentPane.components.forEach { component ->
        if (component.background != backgroundColor) {
            component.background = backgroundColor
        }
    }
    rootContainer.rootPane?.let { rootPane ->
        if (rootPane.background != backgroundColor) {
            rootPane.background = backgroundColor
        }
        val appearance = if (isDark) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua"
        if (rootPane.getClientProperty("apple.awt.windowAppearance") != appearance) {
            rootPane.putClientProperty("apple.awt.windowAppearance", appearance)
        }
    }
    rootContainer.layeredPane?.let { layeredPane ->
        if (layeredPane.background != backgroundColor) {
            layeredPane.background = backgroundColor
        }
    }
}

@Composable
fun SyncWindowThemeBackground(window: AwtWindow) {
    val appColors = LocalAppThemeColors.current
    val awtBackground = appColors.background.toAwtColor()
    val isDark = appColors.isDark

    SideEffect {
        applyWindowThemeBackground(window, awtBackground, isDark)
    }
}

