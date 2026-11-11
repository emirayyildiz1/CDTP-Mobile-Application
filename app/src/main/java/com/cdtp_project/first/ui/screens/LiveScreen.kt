package com.cdtp_project.first.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold

@Composable
fun LiveScreen(
    onFinishTest: () -> Unit,
) {
    ScreenScaffold(title = stringResource(R.string.screen_live)) {
        PlaceholderNote(stringResource(R.string.placeholder_live))
        PrimaryAction(
            text = stringResource(R.string.action_finish_test),
            onClick = onFinishTest,
        )
    }
}
