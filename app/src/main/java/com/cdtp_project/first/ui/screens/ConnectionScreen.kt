package com.cdtp_project.first.ui.screens

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold

@Composable
fun ConnectionScreen(
    onOpenTaskSelect: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_connection),
        actions = {
            TextButton(onClick = onOpenHistory) { Text(stringResource(R.string.screen_history)) }
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.screen_settings)) }
        },
    ) {
        PlaceholderNote(stringResource(R.string.placeholder_connection))
        PrimaryAction(
            text = stringResource(R.string.action_open_task_select),
            onClick = onOpenTaskSelect,
        )
    }
}
