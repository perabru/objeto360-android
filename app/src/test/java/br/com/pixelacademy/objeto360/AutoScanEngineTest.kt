package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.Mascara
import br.com.pixelacademy.objeto360.motor.MotorVisual
import br.com.pixelacademy.objeto360.motor.Vista
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test

class AutoScanEngineTest {
    private val views = MotorVisual.exemploSintetico(24, 96)
    private fun pose(angle: Double) = ScanPose(angle, 0.0, 0.0)

    @Test fun primeirosContornosGeramMalhaParcialERefinamSemMarcarPosicoes() {
        val engine = AutoScanEngine()
        val first = engine.offer(views[0], pose(348.0))
        assertEquals(1, first.views)
        assertNull(first.preview)
        assertFalse(first.canFinish)
        val next = engine.offer(views[2], pose(18.0))
        assertNotNull(next.preview)
        assertFalse(next.canFinish)
        val more = engine.offer(views[4], pose(48.0))
        assertNotSame(next.preview, more.preview)
        val partial = engine.offer(views[6], pose(78.0))
        assertTrue(partial.canFinish)
        assertFalse(partial.complete)
        val partialMesh = engine.finish()
        assertTrue(partialMesh.faces.size > 100)
        val coverageBefore = partial.coverage
        var ended = false
        for (i in 7..23) {
            val update = engine.offer(views[i], pose((348.0 + i * 15.0) % 360.0))
            if (update.complete) {
                assertEquals(100, update.coverage)
                assertTrue(update.coverage > coverageBefore)
                ended = true
                break
            }
        }
        assertTrue("Volta livre deve terminar automaticamente", ended)
        val final = engine.finish()
        val top = final.vertices.filter { it.y >= final.vertices.maxOf { p -> p.y } * .65 }
        assertTrue("O degrau assimétrico permanece no lado real em X", top.map { it.x }.average() > .05)
        assertTrue("O degrau assimétrico permanece no lado real em Z", top.map { it.z }.average() > .02)
        assertTrue(engine.views().any { abs(it.anguloGraus - 105.0) < 0.001 })
    }

    @Test fun poseRepetidaFrameCongeladoFundoVazioEZeniteNaoGeramModelo() {
        val engine = AutoScanEngine()
        assertEquals(0, engine.offer(views[0], null).views)
        val blank = views[0].copy(pixels = IntArray(96*96) { 0xffeeeeee.toInt() })
        assertEquals(0, engine.offer(blank, pose(90.0)).views)
        assertEquals(0, engine.offer(views[0], ScanPose(0.0, 85.0, 0.0)).views)
        val first = engine.offer(views[0], pose(0.0))
        for (i in 1 until 24) {
            assertEquals(1, engine.offer(views[i], pose(2.0)).views)
            val frozen = engine.offer(views[0], pose(i*15.0))
            assertEquals(first.coverage, frozen.coverage)
            assertFalse(frozen.canFinish)
        }
        assertThrows(IllegalArgumentException::class.java) { engine.finish() }
    }

    @Test fun distanciaEnquadramentoERotacaoEmPaisagemSaoCompensados() {
        val engine = AutoScanEngine()
        val image = views[0]
        engine.offer(image, pose(0.0))
        // Simula um segundo quadro com ampliação, translação e rolagem de 90°.
        val n = image.largura
        val moved = IntArray(n*n) { image.pixels[0] }
        for (y in 0 until n) for (x in 0 until n) {
            val sx = ((y - n*.5 + 7.0) / 1.19 + n*.5).roundToInt()
            val sy = (-(x - n*.5 - 4.0) / 1.19 + n*.5).roundToInt()
            if (sx in 0 until n && sy in 0 until n) moved[y*n+x] = image.pixels[sy*n+sx]
        }
        val next = engine.offer(image.copy(pixels=moved), ScanPose(36.0, 0.0, 90.0))
        assertNotNull(next.preview)
        val a = engine.views()[0]
        val b = engine.views()[1]
        val maskA = MotorVisual.segmentar(a).pixels
        val maskB = MotorVisual.segmentar(b).pixels
        val union = maskA.indices.count { maskA[it] || maskB[it] }
        val match = maskA.indices.count { maskA[it] && maskB[it] }
        assertTrue(match.toDouble() / union > .93)
    }

    @Test fun cameraTraseiraMedidaNoMundoTemSentidoConsistenteComMotor() {
        val north = floatArrayOf(1f,0f,0f, 0f,0f,-1f, 0f,1f,0f)
        val east = floatArrayOf(0f,0f,-1f, -1f,0f,0f, 0f,1f,0f)
        val west = floatArrayOf(0f,0f,1f, 1f,0f,0f, 0f,1f,0f)
        val landscape = floatArrayOf(0f,-1f,0f, 0f,0f,-1f, 1f,0f,0f)
        assertEquals(0.0, ScanPose.fromDeviceMatrix(north, 0)!!.heading, 1e-8)
        assertEquals(90.0, ScanPose.fromDeviceMatrix(east, 0)!!.heading, 1e-8)
        assertEquals(-90.0, ScanPose.fromDeviceMatrix(west, 0)!!.heading, 1e-8)
        assertEquals(0.0, ScanPose.fromDeviceMatrix(landscape, 1)!!.roll, 1e-8)
        assertNull(ScanPose.fromDeviceMatrix(floatArrayOf(1f,0f,0f, 0f,1f,0f, 0f,0f,1f), 0))
    }

    @Test fun fundoComParedeEMesaRejeitaPecaCortadaEDuasPecas() {
        val base = views[4]
        val n = base.largura
        val bg = base.pixels[0]
        val rows = base.pixels.mapIndexed { i,c ->
            if (c == bg && i/n > n/2) 0xffaaa89d.toInt() else c
        }.toIntArray()
        assertNotNull(SubjectMask.find(base.copy(pixels=rows)))
        fun blocks(at: List<IntRange>, yRange:IntRange): Vista {
            val pixels = IntArray(n*n) { bg }
            for (xRange in at) for (x in xRange) for(y in yRange) pixels[y*n+x]=0xff102030.toInt()
            return base.copy(pixels=pixels)
        }
        assertNull(SubjectMask.find(blocks(listOf(23..63), 0..40)))
        assertNull(SubjectMask.find(blocks(listOf(20..39, 52..72), 30..65)))
    }

    @Test fun inclinacaoMantemOTopoElevadoEProfundidadeDoDegrau() {
        val elevacoes = List(12) { if (it % 3 == 0) -28.0 else -12.0 }
        val masks = elevacoes.mapIndexed { position, tilt ->
            val yaw = position * 30.0
            val a = Math.toRadians(yaw)
            val b = Math.toRadians(tilt)
            val size = 64
            val mask = BooleanArray(size * size)
            // Projeta dois blocos conhecidos por raios independentes da grade do reconstrutor.
            for (row in 0 until size) for (col in 0 until size) {
                val u = col + .5 - size / 2
                val v = size / 2 - row - .5
                for (distance in -60..60) {
                    val depth = distance * .5
                    val t = v * sin(b) + depth * cos(b)
                    val x = u * cos(a) - t * sin(a)
                    val z = u * sin(a) + t * cos(a)
                    val y = v * cos(b) - depth * sin(b)
                    if ((x in -13.0..13.0 && z in -10.0..10.0 && y in -13.0..0.0) ||
                        (x in 4.0..11.0 && z in 2.0..8.0 && y in 0.0..13.0)) {
                        mask[row * size + col] = true
                        break
                    }
                }
            }
            Mascara(yaw, size, size, mask)
        }
        val mesh = MotorVisual.reconstruirParcial(masks, elevacoes, 32)
        val top = mesh.vertices.filter { it.y > .35 }
        assertTrue(top.size > 20)
        assertTrue(top.map { it.x }.average() > .20)
        assertTrue(top.map { it.z }.average() > .12)
        assertTrue(mesh.vertices.minOf { it.y } < -.45)
    }
}
