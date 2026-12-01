package nl.sajansen.obsscenetimer.themes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import org.bridj.BridJ
import org.bridj.Pointer
import org.bridj.ann.Library
import org.bridj.jawt.JAWTUtils
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.BorderFactory
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JSeparator
import javax.swing.RootPaneContainer
import javax.swing.UIManager
import java.awt.Color as AwtColor
import java.awt.Component as AwtComponent
import java.awt.Window as AwtWindow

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
    val menuBarBorder: Color,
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
        menuBarBorder = baseTheme.MENU_BAR_BORDER_COLOR.toComposeColor(),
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

internal fun isMacOs(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

internal fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")

fun applyMacOsApplicationAppearance(isDark: Boolean) {
    if (!isMacOs()) return
    val appearance = if (isDark) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua"
    System.setProperty("apple.awt.application.appearance", appearance)
}

@Library("dwmapi")
internal object WindowsDwmApi {
    init {
        BridJ.register(WindowsDwmApi::class.java)
    }

    @JvmStatic
    external fun DwmSetWindowAttribute(
        hwnd: Pointer<*>?,
        dwAttribute: Int,
        pvAttribute: Pointer<Int>?,
        cbAttribute: Int,
    ): Int
}

internal object WindowsDwmTheme {
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_BORDER_COLOR = 34
    private const val DWMWA_CAPTION_COLOR = 35
    private const val DWMWA_COLOR_DEFAULT = -1

    fun apply(
        window: AwtWindow,
        backgroundColor: AwtColor,
        borderColor: AwtColor,
        isDark: Boolean,
    ) {
        if (!isWindows() || !window.isDisplayable) return

        try {
            val hwndVal = JAWTUtils.getNativePeerHandle(window)
            if (hwndVal == 0L) return

            @Suppress("DEPRECATION")
            val hwnd = Pointer.pointerToAddress(hwndVal)
            val valuePtr = Pointer.allocateInt()
            try {
                valuePtr.setInt(if (isDark) 1 else 0)
                val darkResult = WindowsDwmApi.DwmSetWindowAttribute(
                    hwnd,
                    DWMWA_USE_IMMERSIVE_DARK_MODE,
                    valuePtr,
                    Int.SIZE_BYTES,
                )
                if (darkResult != 0) {
                    WindowsDwmApi.DwmSetWindowAttribute(
                        hwnd,
                        DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1,
                        valuePtr,
                        Int.SIZE_BYTES,
                    )
                }

                valuePtr.setInt(if (isDark) toColorRef(backgroundColor) else DWMWA_COLOR_DEFAULT)
                WindowsDwmApi.DwmSetWindowAttribute(
                    hwnd,
                    DWMWA_CAPTION_COLOR,
                    valuePtr,
                    Int.SIZE_BYTES,
                )

                valuePtr.setInt(if (isDark) toColorRef(borderColor) else DWMWA_COLOR_DEFAULT)
                WindowsDwmApi.DwmSetWindowAttribute(
                    hwnd,
                    DWMWA_BORDER_COLOR,
                    valuePtr,
                    Int.SIZE_BYTES,
                )
            } finally {
                valuePtr.release()
            }
        } catch (_: Throwable) {
        }
    }

    private fun toColorRef(color: AwtColor): Int {
        return (color.blue shl 16) or (color.green shl 8) or color.red
    }
}

private fun applyMenuComponentTheme(
    component: AwtComponent,
    backgroundColor: AwtColor,
    foregroundColor: AwtColor,
    borderColor: AwtColor,
) {
    when (component) {
        is JMenu -> {
            component.isOpaque = true
            component.background = backgroundColor
            component.foreground = foregroundColor
            component.popupMenu.background = backgroundColor
            component.popupMenu.foreground = foregroundColor
            component.popupMenu.border = BorderFactory.createLineBorder(borderColor)
            component.popupMenu.components.forEach { child ->
                applyMenuComponentTheme(child, backgroundColor, foregroundColor, borderColor)
            }
        }
        is JMenuItem -> {
            component.isOpaque = true
            component.background = backgroundColor
            component.foreground = foregroundColor
        }
        is JSeparator -> {
            component.background = backgroundColor
            component.foreground = borderColor
        }
    }
}

private fun applyMenuBarTheme(
    menuBar: JMenuBar,
    backgroundColor: AwtColor,
    foregroundColor: AwtColor,
    borderColor: AwtColor,
    selectionBackgroundColor: AwtColor,
) {
    UIManager.put("MenuBar.background", backgroundColor)
    UIManager.put("MenuBar.foreground", foregroundColor)
    UIManager.put("MenuBar.borderColor", borderColor)
    UIManager.put("Menu.background", backgroundColor)
    UIManager.put("Menu.foreground", foregroundColor)
    UIManager.put("Menu.selectionBackground", selectionBackgroundColor)
    UIManager.put("Menu.selectionForeground", foregroundColor)
    UIManager.put("MenuItem.background", backgroundColor)
    UIManager.put("MenuItem.foreground", foregroundColor)
    UIManager.put("MenuItem.selectionBackground", selectionBackgroundColor)
    UIManager.put("MenuItem.selectionForeground", foregroundColor)
    UIManager.put("PopupMenu.background", backgroundColor)
    UIManager.put("PopupMenu.foreground", foregroundColor)
    UIManager.put("Separator.background", backgroundColor)
    UIManager.put("Separator.foreground", borderColor)

    menuBar.isOpaque = true
    menuBar.background = backgroundColor
    menuBar.foreground = foregroundColor
    menuBar.border = BorderFactory.createMatteBorder(0, 0, 1, 0, borderColor)
    for (index in 0 until menuBar.menuCount) {
        val menu = menuBar.getMenu(index) ?: continue
        applyMenuComponentTheme(menu, backgroundColor, foregroundColor, borderColor)
    }
}

internal fun applyWindowThemeBackground(
    window: AwtWindow,
    backgroundColor: AwtColor,
    isDark: Boolean,
    foregroundColor: AwtColor = if (isDark) DarkTheme().FONT_COLOR else LightTheme().FONT_COLOR,
    borderColor: AwtColor = if (isDark) DarkTheme().BORDER_COLOR else LightTheme().BORDER_COLOR,
    menuBarBorderColor: AwtColor = if (isDark) DarkTheme().MENU_BAR_BORDER_COLOR else LightTheme().MENU_BAR_BORDER_COLOR,
    selectionBackgroundColor: AwtColor = if (isDark) DarkTheme().LIST_SELECTION_BACKGROUND_COLOR else LightTheme().LIST_SELECTION_BACKGROUND_COLOR,
) {
    if (window.background != backgroundColor) {
        window.background = backgroundColor
    }
    WindowsDwmTheme.apply(window, backgroundColor, borderColor, isDark)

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
        if (isMacOs()) {
            val transparentTitleBar = isDark &&
                System.getProperty("apple.awt.application.appearance") == "NSAppearanceNameDarkAqua"
            if (rootPane.getClientProperty("apple.awt.transparentTitleBar") != transparentTitleBar) {
                rootPane.putClientProperty("apple.awt.transparentTitleBar", transparentTitleBar)
            }
        }
        rootPane.jMenuBar?.let { menuBar ->
            applyMenuBarTheme(
                menuBar = menuBar,
                backgroundColor = backgroundColor,
                foregroundColor = foregroundColor,
                borderColor = menuBarBorderColor,
                selectionBackgroundColor = selectionBackgroundColor,
            )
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
    val awtForeground = appColors.onSurface.toAwtColor()
    val awtBorder = appColors.border.toAwtColor()
    val awtMenuBarBorder = appColors.menuBarBorder.toAwtColor()
    val awtSelectionBackground = appColors.selectionBackground.toAwtColor()
    val isDark = appColors.isDark

    SideEffect {
        applyWindowThemeBackground(
            window = window,
            backgroundColor = awtBackground,
            isDark = isDark,
            foregroundColor = awtForeground,
            borderColor = awtBorder,
            menuBarBorderColor = awtMenuBarBorder,
            selectionBackgroundColor = awtSelectionBackground,
        )
    }

    DisposableEffect(window, awtBackground, awtForeground, awtBorder, awtMenuBarBorder, awtSelectionBackground, isDark) {
        val listener = object : WindowAdapter() {
            override fun windowOpened(e: WindowEvent) {
                applyWindowThemeBackground(
                    window = window,
                    backgroundColor = awtBackground,
                    isDark = isDark,
                    foregroundColor = awtForeground,
                    borderColor = awtBorder,
                    menuBarBorderColor = awtMenuBarBorder,
                    selectionBackgroundColor = awtSelectionBackground,
                )
            }
        }
        window.addWindowListener(listener)
        onDispose {
            window.removeWindowListener(listener)
        }
    }
}

