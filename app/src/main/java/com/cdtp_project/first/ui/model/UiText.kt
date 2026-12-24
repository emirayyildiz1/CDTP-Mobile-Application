package com.cdtp_project.first.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.session.TaskGroup
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.telemetry.RobotCommand
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState

/* Modelleri ekran metnine çeviren yardımcılar. Sayılar her zaman yapılandırmadan gelir. */

@Composable
fun TaskGroup.title(): String = stringResource(
    when (this) {
        TaskGroup.STATIC_BALANCE -> R.string.group_static_balance
        TaskGroup.GUIDANCE -> R.string.group_guidance
        TaskGroup.CHARGING -> R.string.group_charging
        TaskGroup.INTEGRATED -> R.string.group_integrated
    },
)

@Composable
fun TaskType.title(): String = stringResource(
    when (this) {
        TaskType.STATIC_BALANCE -> R.string.task_static_balance
        TaskType.GUIDE_FORWARD -> R.string.task_guide_forward
        TaskType.GUIDE_BACKWARD -> R.string.task_guide_backward
        TaskType.GUIDE_RIGHT -> R.string.task_guide_right
        TaskType.GUIDE_LEFT -> R.string.task_guide_left
        TaskType.CHARGING -> R.string.task_charging
        TaskType.INTEGRATED -> R.string.task_integrated
    },
)

/** Görevin bir satırlık başarı koşulu (bölüm 9: "30 s dengede kalmalı"). */
@Composable
fun TaskType.condition(c: EvaluationConfig = AppConfig.evaluation): String = when (this) {
    TaskType.STATIC_BALANCE -> stringResource(
        R.string.cond_static_balance,
        Formats.plainSeconds(c.staticBalanceDurationMs),
        Formats.plain(c.tipOverDeg),
    )
    TaskType.GUIDE_FORWARD, TaskType.GUIDE_BACKWARD -> stringResource(
        if (this == TaskType.GUIDE_FORWARD) R.string.cond_guide_forward else R.string.cond_guide_backward,
        Formats.plain(c.distanceMinM),
        Formats.plain(c.distanceMaxM),
        Formats.plainSeconds(c.stopAfterMoveMs),
    )
    TaskType.GUIDE_RIGHT, TaskType.GUIDE_LEFT -> stringResource(
        if (this == TaskType.GUIDE_RIGHT) R.string.cond_guide_right else R.string.cond_guide_left,
        Formats.plain(c.turnTargetDeg),
        Formats.plain(c.turnToleranceDeg),
    )
    TaskType.CHARGING -> stringResource(
        R.string.cond_charging,
        Formats.plainSeconds(c.chargeStartMaxDelayMs),
    )
    TaskType.INTEGRATED -> stringResource(
        R.string.cond_integrated,
        Formats.plainSeconds(c.integratedStaticMs),
        Formats.plain(c.targetDistanceM),
    )
}

@Composable
fun MotionState.label(): String = stringResource(
    when (this) {
        MotionState.STATIC -> R.string.motion_static
        MotionState.MOVING -> R.string.motion_moving
        MotionState.TURNING -> R.string.motion_turning
    },
)

@Composable
fun Direction.label(): String = stringResource(
    when (this) {
        Direction.FORWARD -> R.string.direction_forward
        Direction.BACKWARD -> R.string.direction_backward
        Direction.LEFT -> R.string.direction_left
        Direction.RIGHT -> R.string.direction_right
    },
)

@Composable
fun RobotCommand.label(): String = stringResource(
    when (this) {
        RobotCommand.FORWARD -> R.string.direction_forward
        RobotCommand.BACKWARD -> R.string.direction_backward
        RobotCommand.LEFT -> R.string.direction_left
        RobotCommand.RIGHT -> R.string.direction_right
        RobotCommand.STOP -> R.string.command_stop
    },
)

@Composable
fun LinkStatus.text(gapThresholdMs: Long = AppConfig.protocol.linkGapThresholdMs): String = when (this) {
    LinkStatus.Disconnected -> stringResource(R.string.link_disconnected)
    LinkStatus.Connecting -> stringResource(R.string.link_connecting)
    is LinkStatus.Reconnecting -> stringResource(R.string.link_reconnecting, attempt)
    is LinkStatus.Connected -> when {
        lastDataAgeMs == null -> stringResource(R.string.link_connected_waiting, deviceName)
        isGap(gapThresholdMs) -> stringResource(R.string.link_gap, Formats.seconds(lastDataAgeMs))
        else -> stringResource(R.string.link_connected_age, deviceName, Formats.seconds(lastDataAgeMs))
    }
}

/** Cihaz başlığındaki durum; yeniden bağlanırken verinin ne kadardır gelmediğini de yazar. */
@Composable
fun LinkStatus.panelText(lastDataAgeMs: Long?): String =
    if (this is LinkStatus.Reconnecting && lastDataAgeMs != null) {
        stringResource(R.string.link_reconnecting_gap, attempt, Formats.seconds(lastDataAgeMs))
    } else {
        text()
    }

@Composable
fun ConnectionProblem.text(): String = stringResource(
    when (this) {
        ConnectionProblem.PERMISSION_DENIED -> R.string.problem_permission
        ConnectionProblem.BLUETOOTH_OFF -> R.string.problem_bluetooth_off
        ConnectionProblem.LOCATION_OFF -> R.string.problem_location_off
        ConnectionProblem.SCAN_FAILED -> R.string.problem_scan_failed
    },
)

val Verdict.level: StatusLevel
    get() = if (this == Verdict.PASSED) StatusLevel.OK else StatusLevel.ERROR

@Composable
fun Verdict.label(): String =
    stringResource(if (this == Verdict.PASSED) R.string.verdict_passed else R.string.verdict_failed)

val CriterionStatus.level: StatusLevel
    get() = when (this) {
        CriterionStatus.MET -> StatusLevel.OK
        CriterionStatus.NOT_MET -> StatusLevel.ERROR
        CriterionStatus.NOT_MEASURED -> StatusLevel.UNKNOWN
    }

@Composable
fun CriterionStatus.label(): String = stringResource(
    when (this) {
        CriterionStatus.MET -> R.string.criterion_met
        CriterionStatus.NOT_MET -> R.string.criterion_not_met
        CriterionStatus.NOT_MEASURED -> R.string.criterion_not_measured
    },
)

val Integrity.level: StatusLevel
    get() = if (this == Integrity.VERIFIED) StatusLevel.OK else StatusLevel.ERROR

@Composable
fun Integrity.label(): String =
    stringResource(if (this == Integrity.VERIFIED) R.string.integrity_verified else R.string.integrity_broken)
