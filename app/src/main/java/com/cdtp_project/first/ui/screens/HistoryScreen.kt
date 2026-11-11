package com.cdtp_project.first.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.ScreenScaffold

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_history),
        onBack = onBack,
    ) {
        PlaceholderNote(stringResource(R.string.placeholder_history))
    }
}
