package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.MotorVisual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmFrameChecksTest {
    @Test fun aLowFrameRateClipUsesTheActualSamplesFromTheEightPauses() {
        // O contador do dispositivo terminou em 42,3 s. O último quadro do MP4 se estende até 43,466 s.
        val actualTimes = listOf(7456L, 12704L, 18138L, 22423L, 28397L, 32713L, 38116L, 42387L)
        assertEquals(actualTimes, FilmFrameChecks.sampleTimes(43466L, actualTimes))
        assertEquals(actualTimes, FilmFrameChecks.sampleTimes(42390L, actualTimes))
        assertNull(FilmFrameChecks.sampleTimes(42000L, actualTimes))
        assertNull(FilmFrameChecks.sampleTimes(43466L, actualTimes.dropLast(1) + 41308L))
    }

    @Test fun aStaticObjectIsFlaggedEvenWithMinorCompressionChanges() {
        val first = MotorVisual.exemploSintetico(8, 192).first()
        val signatures = (0 until 8).map { angle ->
            val noise = first.pixels.map { color ->
                val blue = ((color and 255) + angle).coerceAtMost(255)
                (color and 0xffffff00.toInt()) or blue
            }.toIntArray()
            FilmFrameChecks.signature(first.copy(pixels = noise))
        }
        assertTrue(FilmFrameChecks.appearsStatic(signatures))
    }

    @Test fun theEightViewsOfTheSteppedExampleRetainTheirDifferences() {
        val signatures = MotorVisual.exemploSintetico(8, 192).map(FilmFrameChecks::signature)
        assertFalse(FilmFrameChecks.appearsStatic(signatures))
    }
}
