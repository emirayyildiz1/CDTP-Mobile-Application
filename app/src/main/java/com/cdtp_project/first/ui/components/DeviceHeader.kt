package com.cdtp_project.first.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.telemetry.DeviceRole
import com.cdtp_project.first.ui.theme.LocalDeviceColors

/** Panelin ait olduğu cihazın adı; TalkBack her değerin başında bunu okur. */
val LocalDeviceName = compositionLocalOf<String?> { null }

/** TalkBack için: "Robot" / "Eldiven". */
@Composable
fun DeviceRole.spokenName(): String =
    stringResource(if (this == DeviceRole.ROBOT) R.string.device_robot else R.string.device_glove)

@Composable
private fun DeviceRole.color(): Color = when (this) {
    DeviceRole.ROBOT -> LocalDeviceColors.current.robot
    DeviceRole.GLOVE -> LocalDeviceColors.current.glove
}

/**
 * Cihaz başlığı: solda kimlik şeridi, ikon, büyük harfli ad ve bağlantı durumu. Kimlik rengi
 * durum anlatmaz; uyarıda yalnız bu başlığın zemini amber/kırmızı olur.
 */
@Composable
fun DeviceHeader(role: DeviceRole, level: StatusLevel, status: String) {
    val spoken = "${role.spokenName()}: $status"
    val alert = level == StatusLevel.WARNING || level == StatusLevel.ERROR
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(if (alert) level.containerColor() else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clearAndSetSemantics {
                heading()
                contentDescription = spoken
            },
    ) {
        Spacer(Modifier.width(6.dp).fillMaxHeight().background(role.color()))
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (role == DeviceRole.ROBOT) R.drawable.ic_device_robot else R.drawable.ic_device_glove,
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(32.dp),
            )
            Column {
                Text(
                    text = stringResource(
                        if (role == DeviceRole.ROBOT) R.string.device_robot_title else R.string.device_glove_title,
                    ),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                StatusLabel(
                    level = level,
                    text = status,
                    style = MaterialTheme.typography.titleMedium,
                    textColor = if (alert) level.color() else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
