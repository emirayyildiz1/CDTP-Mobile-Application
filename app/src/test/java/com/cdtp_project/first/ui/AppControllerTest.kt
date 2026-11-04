package com.cdtp_project.first.ui

import com.cdtp_project.first.evaluation.TaskType
import com.cdtp_project.first.telemetry.ConnectionState
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.TelemetrySource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sistem seviyesi (ekran akışı, arayüzsüz):
 * G-01 (şarj ve eğim canlı), G-02 (kopma ekrana yansır), G-07 (görev seçimi, Testi Başlat/Bitir),
 * G-08 (canlı ekranda sayaç).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppControllerTest {

    private fun TestScope.controller(
        sourceFactory: () -> TelemetrySource = { FakeTelemetrySource() },
    ) = AppController(
        scope = backgroundScope,
        clock = { testScheduler.currentTime },
        sourceFactory = sourceFactory,
    )

    @Test
    fun baslangic_baglantiEkrani_baglantiYok() = runTest {
        val s = controller().state.value
        assertEquals(Screen.Connection, s.screen)
        assertEquals(ConnectionState.Disconnected, s.connectionState)
        assertNull(s.latestSample)
    }

    @Test
    fun baglan_ornekGelir_sarjVeEgimGorunur() = runTest {
        val c = controller()
        c.connect()
        advanceTimeBy(3500)
        val s = c.state.value
        assertEquals(ConnectionState.Connected, s.connectionState)
        assertEquals(4L, s.latestSample?.seq)
        assertEquals(4L, s.stats.samplesReceived)
    }

    @Test
    fun ikinciBaglanCagrisi_yeniBaglantiAcmaz() = runTest {
        var created = 0
        val c = controller { created++; FakeTelemetrySource() }
        c.connect()
        c.connect()
        runCurrent()
        assertEquals(1, created)
    }

    @Test
    fun baglantiyiKes_durumKesik() = runTest {
        val c = controller()
        c.connect()
        advanceTimeBy(1500)
        c.disconnect()
        runCurrent()
        assertEquals(ConnectionState.Disconnected, c.state.value.connectionState)
    }

    @Test
    fun kopmaCanliDurumaYansir() = runTest {
        val c = controller { FakeTelemetrySource(pauseAfterSeq = mapOf(1L to 5000L)) }
        c.connect()
        advanceTimeBy(2500)
        runCurrent()
        assertTrue(c.state.value.stats.isDroppedOut)
        assertEquals(1, c.state.value.stats.dropoutCount)
    }

    @Test
    fun tamAkis_gorevSec_baslat_bitir_sonuc() = runTest {
        val c = controller()
        c.connect()
        c.goToTaskSelection()
        assertEquals(Screen.TaskSelection, c.state.value.screen)

        c.selectTask(TaskType.STATIC_BALANCE)
        assertEquals(Screen.Live, c.state.value.screen)
        assertEquals(TaskType.STATIC_BALANCE, c.state.value.selectedTask)
        assertFalse(c.state.value.isTestRunning)

        advanceTimeBy(700) // başlatmadan önce geçen süre sayılmaz
        c.startTest()
        assertTrue(c.state.value.isTestRunning)

        advanceTimeBy(5050)
        runCurrent()
        val elapsed = c.state.value.elapsedMs
        assertTrue("sayaç ~5000 olmalı: $elapsed", elapsed in 4900..5050)

        advanceTimeBy(1950)
        c.stopTest()
        val s = c.state.value
        assertEquals(Screen.Result, s.screen)
        assertFalse(s.isTestRunning)
        assertNotNull(s.lastResult)
        val result = s.lastResult!!
        assertEquals(TaskType.STATIC_BALANCE, result.task)
        assertEquals(7000L, result.durationMs) // tik aralığına değil saate göre, tam
        assertNotNull(result.lastSample)
    }

    @Test
    fun testBitinceSayacDurur() = runTest {
        val c = controller()
        c.selectTask(TaskType.GUIDANCE)
        c.startTest()
        advanceTimeBy(2000)
        c.stopTest()
        val after = c.state.value.elapsedMs
        advanceTimeBy(3000)
        runCurrent()
        assertEquals(after, c.state.value.elapsedMs)
    }

    @Test
    fun testSurerkenGeri_etkisiz() = runTest {
        val c = controller()
        c.selectTask(TaskType.CHARGING)
        c.startTest()
        c.back()
        assertEquals(Screen.Live, c.state.value.screen)
        assertTrue(c.state.value.isTestRunning)
    }

    @Test
    fun geriNavigasyonu() = runTest {
        val c = controller()
        c.goToTaskSelection()
        c.selectTask(TaskType.INTEGRATED)
        c.back()
        assertEquals(Screen.TaskSelection, c.state.value.screen)
        c.back()
        assertEquals(Screen.Connection, c.state.value.screen)
    }

    @Test
    fun sonuctanYeniTest_gorevSecimineDoner() = runTest {
        val c = controller()
        c.selectTask(TaskType.STATIC_BALANCE)
        c.startTest()
        advanceTimeBy(1000)
        c.stopTest()
        c.newTest()
        val s = c.state.value
        assertEquals(Screen.TaskSelection, s.screen)
        assertEquals(0L, s.elapsedMs)
    }

    @Test
    fun calismayanTestiBitirmek_etkisiz() = runTest {
        val c = controller()
        c.selectTask(TaskType.STATIC_BALANCE)
        c.stopTest()
        assertEquals(Screen.Live, c.state.value.screen)
        assertNull(c.state.value.lastResult)
    }

    @Test
    fun dortGorevVar() {
        assertEquals(
            listOf("Statik Denge", "Robot Yönlendirmesi", "Şarj Etme", "Bütünleşik Görev"),
            TaskType.entries.map { it.title },
        )
    }
}
