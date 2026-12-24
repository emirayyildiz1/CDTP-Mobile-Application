package com.cdtp_project.first.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * Uygulama teması. Dinamik renk (Material You) bilerek kullanılmaz; uygulama her telefonda
 * aynı görünür. Açık/koyu seçim sistem ayarını izler.
 */
@Composable
fun CdtpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatusColors else LightStatusColors,
        LocalPanelColors provides if (darkTheme) DarkPanelColors else LightPanelColors,
        LocalDeviceColors provides if (darkTheme) DarkDeviceColors else LightDeviceColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
