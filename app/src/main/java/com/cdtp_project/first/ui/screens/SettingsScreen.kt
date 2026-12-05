package com.cdtp_project.first.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.theme.ReadingTextStyles

@Composable
fun SettingsScreen(
    developerEnabled: Boolean,
    onVersionTapped: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onBack: () -> Unit,
    onOpenVisionTest: (() -> Unit)? = null,
    onOpenCalibration: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val versionName = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    ScreenScaffold(
        title = stringResource(R.string.screen_settings),
        onBack = onBack,
    ) {
        // Görüntü işleme modülü
        onOpenVisionTest?.let {
            SettingsRow(label = stringResource(R.string.screen_vision_test), value = null, onClick = it)
            HorizontalDivider()
        }
        onOpenCalibration?.let {
            SettingsRow(label = stringResource(R.string.screen_calibration), value = null, onClick = it)
            HorizontalDivider()
        }
        SettingsRow(
            label = stringResource(R.string.settings_version),
            value = versionName,
            onClick = onVersionTapped,
        )
        if (developerEnabled) {
            HorizontalDivider()
            SettingsRow(
                label = stringResource(R.string.screen_developer),
                value = null,
                onClick = onOpenDeveloper,
            )
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        if (value != null) {
            Text(
                text = value,
                style = ReadingTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
