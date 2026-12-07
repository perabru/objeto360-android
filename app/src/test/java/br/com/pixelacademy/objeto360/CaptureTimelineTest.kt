package br.com.pixelacademy.objeto360

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureTimelineTest {
    @Test fun limiteDoGravadorPodeCairEntreDoisQuadros() {
        assertTrue(CaptureTimeline.reachedLastView(42_387, durationLimitReached = true))
        assertEquals(false, CaptureTimeline.reachedLastView(32_000, durationLimitReached = false))
        assertTrue(CaptureTimeline.reachedLastView(43_550, durationLimitReached = false))
    }

    @Test fun capturaOitoVistasUmaPorParada() {
        assertEquals(8, CaptureTimeline.SAMPLE_MS.distinct().size)
        CaptureTimeline.SAMPLE_MS.forEachIndexed { i, sample ->
            assertEquals(i, CaptureTimeline.angleAt(sample))
            assertEquals(i, CaptureTimeline.completedViews(sample))
            assertEquals(i + 1, CaptureTimeline.completedViews(sample + 250))
            if (i != 0) assertTrue(CaptureTimeline.instruction(sample).contains("parada"))
        }
        assertTrue(CaptureTimeline.SAMPLE_MS.last() + 250 < CaptureTimeline.END_MS)
    }

    @Test fun preparaAntesDeGirarETerminaSemCriarNonaVista() {
        assertEquals(0, CaptureTimeline.angleAt(-100))
        assertEquals(0, CaptureTimeline.completedViews(0))
        assertTrue(CaptureTimeline.instruction(0).startsWith("Enquadre"))
        assertEquals(7, CaptureTimeline.angleAt(CaptureTimeline.END_MS))
        assertEquals(8, CaptureTimeline.completedViews(Long.MAX_VALUE))
        assertEquals("Volta concluída.", CaptureTimeline.instruction(CaptureTimeline.END_MS))
    }

    @Test fun cadaEtapaAnunciaGiroAntesDoQuadroDeLeitura() {
        for (i in 1 until 8) {
            val start = CaptureTimeline.PREPARE_MS + i * CaptureTimeline.STEP_MS
            assertEquals(i - 1, CaptureTimeline.angleAt(start - 1))
            assertEquals(i, CaptureTimeline.angleAt(start))
            assertTrue(CaptureTimeline.instruction(start).contains("Gire"))
            assertTrue(CaptureTimeline.instruction(start).contains("${45 * i}°"))
            assertTrue(CaptureTimeline.instruction(CaptureTimeline.SAMPLE_MS[i]).contains("${45 * i}°"))
        }
    }
}
