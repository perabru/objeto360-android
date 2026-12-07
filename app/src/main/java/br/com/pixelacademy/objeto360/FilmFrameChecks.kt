package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.Vista
import kotlin.math.abs

/** Compara blocos de cor para que ruído leve do vídeo não pareça um giro da peça. */
internal object FilmFrameChecks {
    private const val GRID = 16

    /** A janela de 900 ms em torno de cada amostra está inteiramente na pausa do giro. */
    fun sampleTimes(containerMs: Long, frameTimesMs: List<Long>): List<Long>? {
        val times = ArrayList<Long>(CaptureTimeline.SAMPLE_MS.size)
        for (target in CaptureTimeline.SAMPLE_MS) {
            val closest = frameTimesMs.asSequence()
                .filter { it in 0 until containerMs && abs(it - target) <= 900L }
                .minByOrNull { abs(it - target) } ?: return null
            times.add(closest)
        }
        return times
    }

    fun signature(view: Vista): IntArray {
        val result = IntArray(GRID * GRID * 3)
        for (row in 0 until GRID) for (col in 0 until GRID) {
            val left = col * view.largura / GRID
            val right = (col + 1) * view.largura / GRID
            val top = row * view.altura / GRID
            val bottom = (row + 1) * view.altura / GRID
            val count = (right - left) * (bottom - top)
            val offset = 3 * (row * GRID + col)
            for (y in top until bottom) for (x in left until right) {
                val pixel = view.pixels[y * view.largura + x]
                result[offset] += (pixel ushr 16) and 255
                result[offset + 1] += (pixel ushr 8) and 255
                result[offset + 2] += pixel and 255
            }
            for (index in offset..offset + 2) result[index] /= count
        }
        return result
    }

    fun appearsStatic(signatures: List<IntArray>): Boolean {
        val first = signatures.first()
        return signatures.drop(1).all { candidate ->
            var changedBlocks = 0
            for (offset in first.indices step 3) {
                if ((0..2).any { abs(first[offset + it] - candidate[offset + it]) > 12 }) changedBlocks++
            }
            changedBlocks < 3
        }
    }
}
