package com.cdtp_project.first.devtools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.ScreenScaffold

@Composable
fun DeveloperScreen(
    onBack: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_developer),
        onBack = onBack,
    ) {
        PlaceholderNote(stringResource(R.string.placeholder_developer))
    }
}
