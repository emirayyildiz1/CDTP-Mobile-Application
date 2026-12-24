package com.cdtp_project.first.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Tek vurgu rengi: koyu petrol mavisi. Yalnız birincil eylemlerde kullanılır.
private val Petrol = Color(0xFF0F4C5C)
private val PetrolOnDark = Color(0xFF7CC0D0)

// Açık tema: hafif sıcak gri-beyaz zemin.
private val LightBackground = Color(0xFFF6F5F2)
private val LightSurface = Color(0xFFFCFBF9)
private val LightSurfaceDim = Color(0xFFECEAE5)
private val LightInk = Color(0xFF1B1E21)
private val LightInkMuted = Color(0xFF54585D)
private val LightOutline = Color(0xFF8A8D91)
private val LightOutlineSoft = Color(0xFFD3D0CA)

// Koyu tema: koyu lacivert-gri zemin.
private val DarkBackground = Color(0xFF12171D)
private val DarkSurface = Color(0xFF19202A)
private val DarkSurfaceHigh = Color(0xFF222B37)
private val DarkInk = Color(0xFFE4E7EB)
private val DarkInkMuted = Color(0xFFA9B0B9)
private val DarkOutline = Color(0xFF7D8590)
private val DarkOutlineSoft = Color(0xFF364150)

internal val LightScheme = lightColorScheme(
    primary = Petrol,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E6EA),
    onPrimaryContainer = Color(0xFF06303B),
    inversePrimary = PetrolOnDark,
    secondary = LightInkMuted,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceDim,
    onSecondaryContainer = LightInk,
    tertiary = LightInkMuted,
    onTertiary = Color.White,
    tertiaryContainer = LightSurfaceDim,
    onTertiaryContainer = LightInk,
    background = LightBackground,
    onBackground = LightInk,
    surface = LightBackground,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceDim,
    onSurfaceVariant = LightInkMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF2B2F34),
    inverseOnSurface = Color(0xFFF1F0ED),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF7DAD7),
    onErrorContainer = Color(0xFF5C100B),
    outline = LightOutline,
    outlineVariant = LightOutlineSoft,
    scrim = Color.Black,
    surfaceBright = LightSurface,
    surfaceDim = LightSurfaceDim,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = Color(0xFFF1EFEB),
    surfaceContainerHigh = LightSurfaceDim,
    surfaceContainerHighest = Color(0xFFE5E3DD),
)

internal val DarkScheme = darkColorScheme(
    primary = PetrolOnDark,
    onPrimary = Color(0xFF04303A),
    primaryContainer = Petrol,
    onPrimaryContainer = Color(0xFFD5E6EA),
    inversePrimary = Petrol,
    secondary = DarkInkMuted,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = DarkInk,
    tertiary = DarkInkMuted,
    onTertiary = DarkBackground,
    tertiaryContainer = DarkSurfaceHigh,
    onTertiaryContainer = DarkInk,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkBackground,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = DarkInk,
    inverseOnSurface = Color(0xFF1B1E21),
    error = Color(0xFFF2867E),
    onError = Color(0xFF4A0D09),
    errorContainer = Color(0xFF7A1D17),
    onErrorContainer = Color(0xFFF7DAD7),
    outline = DarkOutline,
    outlineVariant = DarkOutlineSoft,
    scrim = Color.Black,
    surfaceBright = DarkSurfaceHigh,
    surfaceDim = DarkBackground,
    surfaceContainerLowest = Color(0xFF0D1116),
    surfaceContainerLow = Color(0xFF151B22),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B3542),
)

/**
 * Anlamsal durum renkleri. Yalnız durum için kullanılır (yeşil = bağlı/geçti,
 * amber = uyarı/yeniden bağlanıyor, kırmızı = kopma/kaldı) ve her zaman yazı ile birlikte verilir.
 * `*Container` renkleri durum şeridi ve karar bandının zeminidir; üzerindeki yazı ana renktir
 * (WCAG AA).
 */
@Immutable
data class StatusColors(
    val ok: Color,
    val warning: Color,
    val error: Color,
    val okContainer: Color,
    val warningContainer: Color,
    val errorContainer: Color,
)

internal val LightStatusColors = StatusColors(
    ok = Color(0xFF1B6E37),
    warning = Color(0xFF7D4F00),
    error = Color(0xFFB3261E),
    okContainer = Color(0xFFDCEFE1),
    warningContainer = Color(0xFFFBEBC9),
    errorContainer = Color(0xFFF9DEDC),
)

internal val DarkStatusColors = StatusColors(
    ok = Color(0xFF7DD69A),
    warning = Color(0xFFF0B648),
    error = Color(0xFFF2958E),
    okContainer = Color(0xFF16301F),
    warningContainer = Color(0xFF362811),
    errorContainer = Color(0xFF3B1917),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

/**
 * Ölçüm kutularının renkleri. Kutu zemini sayfadan bir ton ayrışır; büyük okumaların etiketi ve
 * göstergeleri vurgu renginde (petrol mavisi) yazılır.
 */
@Immutable
data class PanelColors(
    val tile: Color,
    val tileBorder: Color,
    val accent: Color,
    val accentSoft: Color,
)

internal val LightPanelColors = PanelColors(
    tile = Color(0xFFFFFFFF),
    tileBorder = Color(0xFFDCD9D2),
    accent = Color(0xFF0F4C5C),
    accentSoft = Color(0xFFE3EEF0),
)

internal val DarkPanelColors = PanelColors(
    tile = Color(0xFF1A222C),
    tileBorder = Color(0xFF2C3744),
    accent = Color(0xFF7CC0D0),
    accentSoft = Color(0xFF1C3540),
)

val LocalPanelColors = staticCompositionLocalOf { LightPanelColors }

/** Cihaz kimliği tonları (petrol / kum). Yalnız başlıktaki kimlik şeridinde; durum anlatmaz. */
@Immutable
data class DeviceColors(val robot: Color, val glove: Color)

internal val LightDeviceColors = DeviceColors(robot = Color(0xFF2B7386), glove = Color(0xFF9C7F4F))
internal val DarkDeviceColors = DeviceColors(robot = Color(0xFF5FA6B8), glove = Color(0xFFC4AB7D))

val LocalDeviceColors = staticCompositionLocalOf { LightDeviceColors }
