package com.cdtp_project.first.ui.preview

import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.telemetry.RobotCommand
import com.cdtp_project.first.ui.model.ConnectionUiState
import com.cdtp_project.first.ui.model.CriterionRow
import com.cdtp_project.first.ui.model.CriterionStatus
import com.cdtp_project.first.ui.model.GlovePanelState
import com.cdtp_project.first.ui.model.HistoryRow
import com.cdtp_project.first.ui.model.Integrity
import com.cdtp_project.first.ui.model.LinkStats
import com.cdtp_project.first.ui.model.LinkStatus
import com.cdtp_project.first.ui.model.LiveTelemetryUiState
import com.cdtp_project.first.ui.model.LiveUiState
import com.cdtp_project.first.ui.model.ResultUiState
import com.cdtp_project.first.ui.model.RobotConnectionUiState
import com.cdtp_project.first.ui.model.RobotDevice
import com.cdtp_project.first.ui.model.RobotPanelState
import com.cdtp_project.first.ui.model.ScanState
import com.cdtp_project.first.ui.model.TelemetryReadout
import com.cdtp_project.first.ui.model.Verdict
import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState

/**
 * YALNIZ Android Studio önizlemeleri içindir. Uygulama bu değerleri hiçbir zaman ekranda
 * gerçek veri gibi göstermez; gerçek durum telemetri, görüntü ve değerlendirme katmanlarından gelir.
 */
internal object SampleStates {

    val liveConnected = LiveUiState(
        task = TaskType.GUIDE_FORWARD,
        link = LinkStatus.Connected("ROBOT-01", lastDataAgeMs = 400),
        elapsedMs = 7_300,
        batteryPct = 78,
        batteryMv = 11_870,
        tiltDeg = -1.25f,
        cameraConnected = true,
        motion = MotionState.MOVING,
        direction = Direction.FORWARD,
        stats = LinkStats(gapCount = 0, longestGapMs = 0, lostLines = 0),
    )

    val liveGapRecovering = liveConnected.copy(
        task = TaskType.STATIC_BALANCE,
        link = LinkStatus.Connected("ROBOT-01", lastDataAgeMs = 2_400),
        elapsedMs = 18_900,
        tiltDeg = 6.4f,
        recovering = true,
        motion = MotionState.STATIC,
        direction = null,
        stats = LinkStats(gapCount = 1, longestGapMs = 2_400, lostLines = 2),
    )

    val liveNoCamera = liveConnected.copy(
        task = TaskType.CHARGING,
        cameraConnected = false,
        motion = null,
        direction = null,
    )

    val liveReconnecting = LiveUiState(
        task = TaskType.INTEGRATED,
        link = LinkStatus.Reconnecting(attempt = 3),
        elapsedMs = 42_100,
        stats = LinkStats(gapCount = 1, longestGapMs = 3_600, lostLines = 4),
    )

    private val stats = LinkStats(gapCount = 0, longestGapMs = 0, lostLines = 0, malformedLines = 1, meanIntervalMs = 1_003)

    val resultPassed = ResultUiState(
        task = TaskType.GUIDE_FORWARD,
        verdict = Verdict.PASSED,
        durationMs = 12_400,
        criteria = listOf(
            CriterionRow("Yön", "İleri", "İleri", CriterionStatus.MET),
            CriterionRow("Mesafe", "1,04 m", "0,80–1,20 m", CriterionStatus.MET),
            CriterionRow("Duruş", "3,6 s", "≥ 3 s", CriterionStatus.MET),
            CriterionRow("Kutu", "Üzerinde", "Üzerinde", CriterionStatus.MET),
        ),
        stats = stats,
        batteryStartPct = 79,
        batteryEndPct = 78,
        maxAbsTiltDeg = 4.2f,
    )

    val resultFailed = resultPassed.copy(
        task = TaskType.STATIC_BALANCE,
        verdict = Verdict.FAILED,
        durationMs = 30_000,
        criteria = listOf(
            CriterionRow("Süre", "30,0 s", "≥ 30 s", CriterionStatus.MET),
            CriterionRow("Hareket", "Duruyor", "Duruyor", CriterionStatus.MET),
            CriterionRow("En büyük |eğim|", "12,8°", "≤ 30°", CriterionStatus.MET),
            CriterionRow("Kutu", "—", "Üzerinde", CriterionStatus.NOT_MEASURED),
        ),
        maxAbsTiltDeg = 12.8f,
    )

    val connection = ConnectionUiState(
        link = LinkStatus.Connected("ROBOT-01", lastDataAgeMs = 300),
        devices = listOf(
            RobotDevice("ROBOT-01", "24:6F:28:A1:3C:90", lastUsed = true),
            RobotDevice(null, "24:6F:28:12:7D:01", lastUsed = false),
        ),
        selectedAddress = "24:6F:28:A1:3C:90",
        telemetry = TelemetryReadout(
            tiltDeg = -1.25f,
            batteryPct = 78,
            batteryMv = 11_870,
            seq = 152,
            robotTimeMs = 152_034,
            lastDataAgeMs = 300,
            stats = LinkStats(gapCount = 0, longestGapMs = 0, lostLines = 0, malformedLines = 1, meanIntervalMs = 1_003),
        ),
    )

    val robotConnection = RobotConnectionUiState(
        link = LinkStatus.Connected("ROBOT-01", lastDataAgeMs = 300),
        devices = listOf(RobotDevice("ROBOT-01", "24:6F:28:A1:3C:90", lastUsed = true, isRobot = true)),
        selectedAddress = "24:6F:28:A1:3C:90",
        lastDataAgeMs = 300,
    )

    val liveTelemetry = LiveTelemetryUiState(
        robot = RobotPanelState(
            link = robotConnection.link,
            lastDataAgeMs = 300,
            batteryPct = 78,
            tiltDeg = -1.25f,
        ),
        glove = GlovePanelState(
            link = LinkStatus.Connected("ELDIVEN", lastDataAgeMs = 500),
            lastDataAgeMs = 500,
            telemetry = TelemetryReadout(
                command = RobotCommand.FORWARD,
                seq = 12,
                robotTimeMs = 12_034,
                lastDataAgeMs = 500,
                stats = LinkStats(meanIntervalMs = 1_003),
            ),
        ),
    )

    val liveTelemetryRobotGap = LiveTelemetryUiState(
        robot = liveTelemetry.robot.copy(
            link = LinkStatus.Connected("ROBOT-01", lastDataAgeMs = 2_400),
            lastDataAgeMs = 2_400,
            gapCount = 1,
            longestGapMs = 2_400,
        ),
    )

    val connectionEmpty = ConnectionUiState(scan = ScanState.FINISHED)

    val history = listOf(
        HistoryRow("s3", "11.11.2026 14:32", TaskType.GUIDE_FORWARD, Verdict.PASSED, Integrity.VERIFIED),
        HistoryRow("s2", "11.11.2026 14:20", TaskType.STATIC_BALANCE, Verdict.FAILED, Integrity.VERIFIED),
        HistoryRow("s1", "10.11.2026 16:05", TaskType.CHARGING, Verdict.PASSED, Integrity.BROKEN),
    )
}
