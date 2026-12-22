package com.cdtp_project.first.ui.model

import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.session.TaskGroup
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.telemetry.ProtocolConfig
import com.cdtp_project.first.ui.components.StatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Karşıladığı gereksinimler: G-02 (2 s'yi aşan veri boşluğu kopma olarak gösterilir),
 * G-08 (durum şeridi), G-19 (durum rengi anlamı), G-07 (dört görev ve dört alt görev),
 * G-24 (Geliştirici ekranı yapılandırmayı olduğu gibi gösterir).
 */
class UiModelsTest {

    private val threshold = 2_000L

    @Test
    fun baglantiDurumu_seviyeleri() {
        assertEquals(StatusLevel.NEUTRAL, LinkStatus.Disconnected.level(threshold))
        assertEquals(StatusLevel.NEUTRAL, LinkStatus.Connecting.level(threshold))
        assertEquals(StatusLevel.WARNING, LinkStatus.Reconnecting(attempt = 2).level(threshold))
        assertEquals(StatusLevel.WARNING, LinkStatus.Connected("ROBOT-01", lastDataAgeMs = null).level(threshold))
    }

    @Test
    fun veriYasi_sinirda_kopmaDegil_asincaKopma() {
        assertEquals(StatusLevel.OK, LinkStatus.Connected("ROBOT-01", 300).level(threshold))
        assertEquals(StatusLevel.OK, LinkStatus.Connected("ROBOT-01", 2_000).level(threshold))
        assertEquals(StatusLevel.ERROR, LinkStatus.Connected("ROBOT-01", 2_001).level(threshold))
        assertTrue(LinkStatus.Connected("ROBOT-01", 2_001).isGap(threshold))
    }

    @Test
    fun gorevler_dortGrup_yonlendirmeDortAltGorev() {
        assertEquals(4, TaskGroup.entries.size)
        assertEquals(
            listOf(TaskType.GUIDE_FORWARD, TaskType.GUIDE_BACKWARD, TaskType.GUIDE_RIGHT, TaskType.GUIDE_LEFT),
            TaskType.entries.filter { it.group == TaskGroup.GUIDANCE },
        )
        TaskGroup.entries.forEach { g -> assertTrue(TaskType.entries.any { it.group == g }) }
    }

    @Test
    fun gelistiriciYapilandirmaSatirlari_degerleriOlduguGibiVerir() {
        val rows = configRows(EvaluationConfig()).toMap()
        assertEquals("30000", rows["staticBalanceDurationMs"])
        assertEquals("0.8", rows["distanceMinM"])
        assertEquals("5000", rows["chargeStartMaxDelayMs"])
        val proto = configRows(ProtocolConfig()).toMap()
        assertEquals("128", proto["maxLineLength"])
        assertEquals("6e400001-b5a3-f393-e0a9-e50e24dcca9e", proto["bleServiceUuid"])
    }
}
