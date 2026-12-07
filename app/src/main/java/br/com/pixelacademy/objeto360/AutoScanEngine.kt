package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.Malha
import br.com.pixelacademy.objeto360.motor.Mascara
import br.com.pixelacademy.objeto360.motor.MotorVisual
import br.com.pixelacademy.objeto360.motor.Vista
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class ScanPose(val heading: Double, val elevation: Double, val roll: Double) {
    companion object {
        /** -Z é o eixo óptico da câmera traseira. A matriz leva coordenadas do aparelho para o mundo. */
        fun fromDeviceMatrix(r: FloatArray, displayRotation: Int): ScanPose? {
            if (r.size != 9 || r.any { !it.isFinite() }) return null
            if (hypot(r[2].toDouble(), r[5].toDouble()) < .17) return null
            val (upX, upY) = when (displayRotation) {
                0 -> r[6] to r[7]
                1 -> -r[7] to r[6]
                2 -> -r[6] to -r[7]
                3 -> r[7] to -r[6]
                else -> return null
            }
            return ScanPose(
                Math.toDegrees(atan2(-r[2].toDouble(), -r[5].toDouble())),
                Math.toDegrees(asin((-r[8].toDouble()).coerceIn(-1.0, 1.0))),
                Math.toDegrees(atan2(upX.toDouble(), upY.toDouble())),
            )
        }
    }
}

internal data class AutoScanProgress(
    val views: Int, val coverage: Int, val hint: String, val preview: Malha?,
    val canFinish: Boolean, val complete: Boolean,
)

private fun wrap(value: Double, turn: Double = 360.0) = ((value % turn) + turn) % turn
private fun separation(a: Double, b: Double) = abs(wrap(a - b + 180.0) - 180.0)
private fun gaps(bearings: List<Double>, turn: Double): List<Double> {
    val sorted = bearings.map { wrap(it, turn) }.sorted()
    return sorted.indices.map { i -> (if (i == sorted.lastIndex) sorted.first() + turn else sorted[i + 1]) - sorted[i] }
}

/** Um único executor alimenta o motor e recebe instantâneos de malha imutáveis. */
internal class AutoScanEngine {
    private val shots = ArrayList<Observation>()
    private var aligned = emptyList<AlignedView>()
    private var targetHeight = 0.0
    private var firstHeading = 0.0
    private var preview: Malha? = null
    private var coverage = 0
    private var canFinish = false
    private var complete = false

    private fun state(hint: String) = AutoScanProgress(shots.size, coverage, hint, preview, canFinish, complete)

    fun offer(frame: Vista, pose: ScanPose?): AutoScanProgress {
        if (complete) return state("Cobertura concluída.")
        if (pose == null || !pose.heading.isFinite() || !pose.elevation.isFinite() || !pose.roll.isFinite())
            return state("Aguardando a orientação do celular.")
        if (abs(pose.elevation) > 58.0) return state("Enquadre a peça pela lateral para captar o volume.")
        val angle = if (shots.isEmpty()) 0.0 else wrap(pose.heading - firstHeading)
        if (shots.any { separation(it.angle, angle) < 12.0 }) {
            return state(if (canFinish) "Captando novas superfícies. Você já pode finalizar." else "Caminhe devagar ao redor da peça.")
        }
        val previous = shots.lastOrNull()
        if (previous != null && previous.frame.pixels.contentEquals(frame.pixels))
            return state("Aguardando uma nova imagem da peça.")
        val shot = Observation.measure(frame, pose, angle)
            ?: return state("Enquadre a peça inteira, com margem e um fundo simples.")
        val size = frame.largura
        if (previous != null && previous.frame.largura != size) return state("Aguardando o enquadramento da câmera.")
        // A peça tem a mesma altura física; a largura observada pode mudar bastante durante a volta.
        // A escala comum só é reduzida quando uma silhueta mais larga pede espaço na imagem.
        val height = min(if (previous == null) size * .54 else targetHeight, size * .84 * shot.height / shot.width)
        val updated = if (height != targetHeight) shots.map { it.align(height) } + shot.align(height) else aligned + shot.align(height)
        val bearings = updated.map { it.view.anguloGraus }
        val span = 360.0 - gaps(bearings, 360.0).max()
        var updatedPreview = preview
        if (bearings.size >= 2 && gaps(bearings, 180.0).max() <= 153.0) {
            updatedPreview = try {
                MotorVisual.reconstruirParcial(updated.map { it.mask }, updated.map { it.elevation }, 22)
            } catch (_: IllegalArgumentException) {
                return state("Aproxime o enquadramento da peça e mantenha-a no centro.")
            }
        }

        if (previous == null) firstHeading = pose.heading
        shots.add(shot)
        targetHeight = height
        aligned = updated
        preview = updatedPreview
        val circleGaps = gaps(bearings, 360.0)
        // União de faixas observadas; repetir o mesmo setor nunca aumenta a cobertura.
        coverage = (circleGaps.sumOf { min(45.0, it) } / 3.6).roundToInt()
        canFinish = preview != null && bearings.size >= 4 && span >= 80.0 && gaps(bearings, 180.0).max() <= 100.0
        complete = canFinish && bearings.size >= 8 && circleGaps.max() <= 50.0 && coverage >= 94
        if (complete) coverage = 100 else coverage = min(99, coverage)
        return state(when {
            complete -> "Cobertura concluída."
            canFinish -> "Modelo atualizado. Continue contornando a peça ou finalize."
            preview != null -> "Primeiro volume reconstruído. Continue em movimento."
            else -> "Contorno captado. Caminhe devagar ao redor da peça."
        })
    }

    fun views(): List<Vista> = aligned.map { it.view }
    fun finish(): Malha {
        require(canFinish) { "Ainda há poucas superfícies para salvar o modelo." }
        return MotorVisual.reconstruirParcial(aligned.map { it.mask }, aligned.map { it.elevation }, 44)
    }
}

private data class AlignedView(val view: Vista, val mask: Mascara, val elevation: Double)

private class Observation(
    val frame: Vista, val angle: Double, private val pose: ScanPose, private val subject: BooleanArray,
    private val centerX: Double, private val centerY: Double, val width: Double, val height: Double,
    private val rc: Double, private val rs: Double,
) {
    companion object {
        fun measure(frame: Vista, pose: ScanPose, angle: Double): Observation? {
            val n = frame.largura
            if (n != frame.altura || n !in 48..384 || frame.pixels.size != n * n) return null
            val subject = SubjectMask.find(frame) ?: return null
            val roll = Math.toRadians(pose.roll)
            val rc = cos(roll)
            val rs = sin(roll)
            var minX = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            for (i in subject.indices) if (subject[i]) {
                val x = i % n
                val y = i / n
                val ux = x * rc + y * rs
                val uy = -x * rs + y * rc
                minX = minOf(minX, ux)
                maxX = maxOf(maxX, ux)
                minY = minOf(minY, uy)
                maxY = maxOf(maxY, uy)
            }
            val cx = (minX + maxX) / 2
            val cy = (minY + maxY) / 2
            val w = maxX - minX + 1
            val h = maxY - minY + 1
            if (min(w, h) < n * .065 || h < n * .10) return null
            return Observation(frame.copy(pixels = frame.pixels.copyOf()), angle, pose, subject, cx * rc - cy * rs, cx * rs + cy * rc, w, h, rc, rs)
        }
    }

    fun align(targetHeight: Double): AlignedView {
        val n = frame.largura
        val scale = height / targetHeight
        val image = IntArray(n * n) { frame.pixels[0] }
        val mask = BooleanArray(n * n)
        for (y in 1 until n - 1) {
            val dy = (y + .5 - n / 2.0) * scale
            for (x in 1 until n - 1) {
                val dx = (x + .5 - n / 2.0) * scale
                val sx = (centerX + dx * rc - dy * rs).roundToInt()
                val sy = (centerY + dx * rs + dy * rc).roundToInt()
                if (sx in 0 until n && sy in 0 until n) {
                    val dest = y * n + x
                    val src = sy * n + sx
                    image[dest] = frame.pixels[src]
                    mask[dest] = subject[src]
                }
            }
        }
        return AlignedView(Vista(angle, n, n, image), Mascara(angle, n, n, mask), pose.elevation)
    }
}
