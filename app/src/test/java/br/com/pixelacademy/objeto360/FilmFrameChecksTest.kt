package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.MotorVisual
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmFrameChecksTest {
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
