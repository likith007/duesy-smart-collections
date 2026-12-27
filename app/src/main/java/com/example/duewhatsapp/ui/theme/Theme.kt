package com.example.duewhatsapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(
    val key: String,
    val label: String,
) {
    AUTO("auto", "System default (recommended)"),
    GREEN("green", "Green"),
    BLUE("blue", "Blue"),
    DARK("dark", "Dark"),
    CONTRAST("contrast", "High contrast"),
    ;

    companion object {
        fun fromKey(key: String?): AppThemeMode = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/**
 * Semantic colours that are not part of Material 3's [androidx.compose.material3.ColorScheme].
 * All UI code must read these tokens (or MaterialTheme.colorScheme) instead of hard-coded hex
 * values so that light, dark, blue and high-contrast themes remain readable and accessible.
 */
@Immutable
data class DuesyColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val headerStart: Color,
    val headerEnd: Color,
    val headerContent: Color,
    val headerMutedContent: Color,
)

val LocalDuesyColors =
    staticCompositionLocalOf {
        // Defaults mirror the Green light theme; provided properly by DueWhatsAppTheme.
        DuesyColors(
            success = Color(0xFF16865D),
            onSuccess = Color.White,
            successContainer = Color(0xFFDDF7EE),
            onSuccessContainer = Color(0xFF0A4A39),
            warning = Color(0xFFB86A00),
            onWarning = Color.White,
            warningContainer = Color(0xFFFFF0D6),
            onWarningContainer = Color(0xFF5A3A00),
            info = Color(0xFF2F6FDB),
            onInfo = Color.White,
            infoContainer = Color(0xFFDCE9FF),
            onInfoContainer = Color(0xFF123A75),
            headerStart = Color(0xFF065F46),
            headerEnd = Color(0xFF42D6A4),
            headerContent = Color.White,
            headerMutedContent = Color(0xFFD1FAE5),
        )
    }

/** Convenient accessor: `DuesyTheme.colors.success`. */
object DuesyTheme {
    val colors: DuesyColors
        @Composable
        @ReadOnlyComposable
        get() = LocalDuesyColors.current
}

private val BrandEmerald = Color(0xFF087F5B)
private val BrandMint = Color(0xFF42D6A4)
private val BrandDarkBg = Color(0xFF101B18)
private val BrandLightBg = Color(0xFFF5FAF7)
private val BrandPrimaryText = Color(0xFF17231F)
private val BrandSecondaryText = Color(0xFF5C6B64)
private val BrandSuccess = Color(0xFF16865D)
private val BrandWarning = Color(0xFFB86A00)
private val BrandError = Color(0xFFD94848)

private fun green() =
    lightColorScheme(
        primary = BrandEmerald,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD8EFE7),
        onPrimaryContainer = Color(0xFF063F2E),
        secondary = Color(0xFF0E7F66),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDDF7EE),
        onSecondaryContainer = Color(0xFF0A4A39),
        tertiary = BrandWarning,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFF0D6),
        onTertiaryContainer = Color(0xFF5A3A00),
        background = BrandLightBg,
        onBackground = BrandPrimaryText,
        surface = Color(0xFFFFFFFF),
        onSurface = BrandPrimaryText,
        surfaceVariant = Color(0xFFE8EFEC),
        onSurfaceVariant = BrandSecondaryText,
        outline = Color(0xFFB7C7C1),
        error = BrandError,
        onError = Color.White,
    )

private fun blue() =
    lightColorScheme(
        primary = Color(0xFF2F6FDB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE9FF),
        onPrimaryContainer = Color(0xFF123A75),
        secondary = BrandEmerald,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD8EFE7),
        onSecondaryContainer = Color(0xFF063F2E),
        tertiary = BrandWarning,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFF0D6),
        onTertiaryContainer = Color(0xFF5A3A00),
        background = Color(0xFFF5F8FC),
        onBackground = Color(0xFF18212B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF18212B),
        surfaceVariant = Color(0xFFEAF0F7),
        onSurfaceVariant = Color(0xFF526173),
        outline = Color(0xFFAFC0D4),
        error = BrandError,
        onError = Color.White,
    )

private fun contrast() =
    lightColorScheme(
        primary = Color(0xFF004D39),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCFEFE2),
        onPrimaryContainer = Color(0xFF00251B),
        secondary = Color(0xFF004A99),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD6E7FF),
        onSecondaryContainer = Color(0xFF001B3D),
        tertiary = Color(0xFF7A4700),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE6BF),
        onTertiaryContainer = Color(0xFF2A1700),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF0A1211),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0A1211),
        surfaceVariant = Color(0xFFE6EEEA),
        onSurfaceVariant = Color(0xFF24332F),
        outline = Color(0xFF4E635C),
        error = Color(0xFFB3261E),
        onError = Color.White,
    )

private fun dark() =
    darkColorScheme(
        primary = BrandMint,
        onPrimary = Color(0xFF00382A),
        primaryContainer = Color(0xFF114B3C),
        onPrimaryContainer = Color(0xFFD5F7EC),
        secondary = Color(0xFF8ADBC3),
        onSecondary = Color(0xFF00382A),
        secondaryContainer = Color(0xFF1D3A33),
        onSecondaryContainer = Color(0xFFD5F7EC),
        tertiary = Color(0xFFF2C36B),
        onTertiary = Color(0xFF3D2A00),
        tertiaryContainer = Color(0xFF5A430F),
        onTertiaryContainer = Color(0xFFFFE7B8),
        background = BrandDarkBg,
        onBackground = Color(0xFFE4ECE9),
        surface = Color(0xFF172321),
        onSurface = Color(0xFFE4ECE9),
        surfaceVariant = Color(0xFF22302D),
        onSurfaceVariant = Color(0xFFB8C8C2),
        outline = Color(0xFF6F827B),
        error = Color(0xFFFF8A84),
        onError = Color(0xFF5A1110),
    )

private fun lightDuesyColors() =
    DuesyColors(
        success = BrandSuccess,
        onSuccess = Color.White,
        successContainer = Color(0xFFDDF7EE),
        onSuccessContainer = Color(0xFF0A4A39),
        warning = BrandWarning,
        onWarning = Color.White,
        warningContainer = Color(0xFFFFF0D6),
        onWarningContainer = Color(0xFF5A3A00),
        info = Color(0xFF2F6FDB),
        onInfo = Color.White,
        infoContainer = Color(0xFFDCE9FF),
        onInfoContainer = Color(0xFF123A75),
        headerStart = Color(0xFF065F46),
        headerEnd = Color(0xFF0E7F66),
        headerContent = Color.White,
        headerMutedContent = Color(0xFFD1FAE5),
    )

private fun contrastDuesyColors() =
    lightDuesyColors().copy(
        success = Color(0xFF005C3C),
        successContainer = Color(0xFFC9F2E0),
        onSuccessContainer = Color(0xFF002E1D),
        warning = Color(0xFF7A4700),
        warningContainer = Color(0xFFFFE6BF),
        onWarningContainer = Color(0xFF2A1700),
        info = Color(0xFF004A99),
        headerStart = Color(0xFF00382A),
        headerEnd = Color(0xFF005C3C),
        headerMutedContent = Color(0xFFFFFFFF),
    )

private fun darkDuesyColors() =
    DuesyColors(
        success = Color(0xFF6FDDB4),
        onSuccess = Color(0xFF00382A),
        successContainer = Color(0xFF114B3C),
        onSuccessContainer = Color(0xFFD5F7EC),
        warning = Color(0xFFF2C36B),
        onWarning = Color(0xFF3D2A00),
        warningContainer = Color(0xFF5A430F),
        onWarningContainer = Color(0xFFFFE7B8),
        info = Color(0xFF9CC2FF),
        onInfo = Color(0xFF0A2E5C),
        infoContainer = Color(0xFF1B3D6E),
        onInfoContainer = Color(0xFFDCE9FF),
        headerStart = Color(0xFF0B3F33),
        headerEnd = Color(0xFF11604F),
        headerContent = Color(0xFFE9FFF7),
        headerMutedContent = Color(0xFFCDEFE3),
    )

@Composable
fun DueWhatsAppTheme(
    themeMode: AppThemeMode = AppThemeMode.AUTO,
    darkTheme: Boolean = false, // kept for source compatibility; AUTO follows the system
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark =
        when (themeMode) {
            AppThemeMode.DARK -> true
            AppThemeMode.AUTO -> systemDark
            else -> false
        }
    val colors =
        when (themeMode) {
            AppThemeMode.AUTO -> if (systemDark) dark() else green()
            AppThemeMode.GREEN -> green()
            AppThemeMode.BLUE -> blue()
            AppThemeMode.CONTRAST -> contrast()
            AppThemeMode.DARK -> dark()
        }
    val extended =
        when {
            isDark -> darkDuesyColors()
            themeMode == AppThemeMode.CONTRAST -> contrastDuesyColors()
            else -> lightDuesyColors()
        }
    CompositionLocalProvider(LocalDuesyColors provides extended) {
        MaterialTheme(
            colorScheme = colors,
            typography = androidx.compose.material3.Typography(),
            content = content,
        )
    }
}
