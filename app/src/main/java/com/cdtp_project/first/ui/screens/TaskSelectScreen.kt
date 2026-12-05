package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.session.TaskGroup
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.model.condition
import com.cdtp_project.first.ui.model.title
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.LocalPanelColors

/**
 * Görev seçimi (bölüm 9): dört görev ve Yönlendirme için dört alt görev; her seçenekte bir
 * satırlık başarı koşulu. [startBlockedReason] doluysa "Testi Başlat" pasiftir ve neden yazılır.
 */
@Composable
fun TaskSelectScreen(
    selected: TaskType?,
    startBlockedReason: String?,
    onSelect: (TaskType) -> Unit,
    onBack: () -> Unit,
    onStartTest: () -> Unit,
    /** Görüntü işleme: kamera önizlemesi ve kurulum durumu ("Testi Başlat"ın üstünde). */
    cameraContent: (@Composable () -> Unit)? = null,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_task_select),
        onBack = onBack,
    ) {
        Column(Modifier.selectableGroup()) {
            TaskGroup.entries.forEachIndexed { index, group ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                val tasks = TaskType.entries.filter { it.group == group }
                if (tasks.size > 1) {
                    SectionLabel(group.title())
                    tasks.forEach { TaskRow(it, it == selected, indent = true) { onSelect(it) } }
                } else {
                    TaskRow(tasks.single(), tasks.single() == selected, indent = false, prefix = group.title()) {
                        onSelect(tasks.single())
                    }
                }
            }
        }

        val reason = when {
            startBlockedReason != null -> startBlockedReason
            selected == null -> stringResource(R.string.task_select_none)
            else -> null
        }
        cameraContent?.invoke()
        PrimaryAction(
            text = stringResource(R.string.action_start_test),
            onClick = onStartTest,
            enabled = reason == null,
        )
        if (reason != null) {
            StatusLabel(
                level = StatusLevel.NEUTRAL,
                text = reason,
                textColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TaskRow(
    task: TaskType,
    isSelected: Boolean,
    indent: Boolean,
    prefix: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = if (indent) 16.dp else 0.dp)
            .background(
                if (isSelected) LocalPanelColors.current.accentSoft else Color.Transparent,
                MaterialTheme.shapes.small,
            )
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column {
            Text(
                text = prefix ?: task.title(),
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) LocalPanelColors.current.accent else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = task.condition(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Seçili", widthDp = 400, heightDp = 860)
@Composable
private fun TaskSelectPreview() = CdtpTheme {
    TaskSelectScreen(TaskType.GUIDE_RIGHT, null, {}, {}, {})
}

@Preview(name = "Bağlantı yok · koyu", widthDp = 400, heightDp = 860, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TaskSelectBlockedPreview() = CdtpTheme(darkTheme = true) {
    TaskSelectScreen(TaskType.STATIC_BALANCE, "Robot bağlı değil. Önce Bağlantı ekranından bağlanın.", {}, {}, {})
}
