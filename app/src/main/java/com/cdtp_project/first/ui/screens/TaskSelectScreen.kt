package com.cdtp_project.first.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold

@Composable
fun TaskSelectScreen(
    onBack: () -> Unit,
    onStartTest: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_task_select),
        onBack = onBack,
    ) {
        PlaceholderNote(stringResource(R.string.placeholder_task_select))
        PrimaryAction(
            text = stringResource(R.string.action_start_test),
            onClick = onStartTest,
        )
    }
}
