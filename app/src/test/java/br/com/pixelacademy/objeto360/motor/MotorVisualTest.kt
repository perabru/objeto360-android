package br.com.pixelacademy.objeto360.motor

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class MotorVisualTest {
    private val vistas by lazy { MotorVisual.exemploSintetico(8, 192) }
    private val forma by lazy { MotorVisual.reconstruir(vistas, 40) }

    @Test
    fun fundoEContornoSaoIdentificaveis() {
        val m = MotorVisual.segmentar(vistas.first())
        assertFalse(m.pixels[0])
        assertTrue(m.pixels[110 * 192 + 75])
        assertTrue(m.pixels[60 * 192 + 120])
        assertFalse(m.pixels[60 * 192 + 60])
        val reduzida = MotorVisual.segmentar(vistas.first(), 200)
        assertTrue(reduzida.pixels.count { it } <= m.pixels.count { it })
    }

    @Test
    fun rejeitaFundoDesigualCampoVazioBordaEExcesso() {
        val foto = vistas.first()
        val fundo = foto.pixels.first()
        val branco = IntArray(foto.pixels.size) { fundo }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.segmentar(foto.copy(pixels = branco))
        }
        val canto = foto.pixels.copyOf()
        for (y in 0 until 12) for (x in 0 until 12) canto[y * 192 + x] = 0xff000000.toInt()
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.segmentar(foto.copy(pixels = canto))
        }
        val corte = foto.pixels.copyOf()
        corte[96] = 0xff000000.toInt()
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.segmentar(foto.copy(pixels = corte))
        }
        val cheio = BooleanArray(foto.pixels.size) { true }
        val masks = vistas.map { MotorVisual.segmentar(it) }.toMutableList()
        masks[0] = masks[0].copy(pixels = cheio)
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruirMascaras(masks)
        }
    }

    @Test
    fun rotacaoTemSentidoEReconstrucaoUsaEixoComum() {
        // O degrau superior está em (+X,+Z). Ele aparece à direita tanto a 0° quanto a 90°.
        fun centroTopo(v: Vista): Double {
            val m = MotorVisual.segmentar(v)
            val y = (v.altura * 0.35).toInt()
            return (0 until v.largura).filter { m.pixels[y * v.largura + it] }.average()
        }
        assertTrue(centroTopo(vistas[0]) > 96)
        assertTrue(centroTopo(vistas[2]) > 96)
        assertTrue(centroTopo(vistas[4]) < 96)
        assertTrue(centroTopo(vistas[6]) < 96)
        val alto = forma.vertices.filter { it.y > forma.vertices.maxOf { p -> p.y } * 0.7 }
        assertTrue(alto.map { it.x }.average() > 0.05)
        assertTrue(alto.map { it.z }.average() > 0.03)
        val inversa =
            MotorVisual.reconstruir(vistas.map { it.copy(anguloGraus = -it.anguloGraus) }, 40)
        val topoInverso =
            inversa.vertices.filter { it.y > inversa.vertices.maxOf { p -> p.y } * 0.7 }
        assertTrue(topoInverso.map { it.z }.average() < -0.03)
    }

    @Test
    fun coberturaResolucaoCalibracaoETamanhoInvalidosSaoRejeitados() {
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas.take(7))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas.map { it.copy(anguloGraus = 0.0) })
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas.mapIndexed { i, v -> v.copy(anguloGraus = i * 15.0) })
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas, resolucao = 5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas, alturaMm = Double.NaN)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruir(vistas.take(7) + MotorVisual.exemploSintetico(8, 96).last())
        }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.segmentar(vistas[0].copy(anguloGraus = Double.NaN))
        }
    }

    @Test
    fun mascarasInconsistentesFalhamSemModeloDeReserva() {
        val masks =
            vistas.mapIndexed { index, v ->
                val pixels = BooleanArray(192 * 192)
                val ys = if (index == 0) 12..34 else 120..160
                for (y in ys) for (x in 70..122) pixels[y * 192 + x] = true
                Mascara(v.anguloGraus, 192, 192, pixels)
            }
        assertThrows(IllegalArgumentException::class.java) {
            MotorVisual.reconstruirMascaras(masks)
        }
    }

    @Test
    fun triangulosFormamSuperficieComNormaisExternas() {
        val arestas = mutableMapOf<Pair<Int, Int>, Int>()
        var volumeSeis = 0.0
        fun edge(i: Int, j: Int) {
            val key = minOf(i, j) to maxOf(i, j)
            arestas[key] = (arestas[key] ?: 0) + 1
        }
        for (f in forma.faces) {
            val a = forma.vertices[f.a]
            val b = forma.vertices[f.b]
            val c = forma.vertices[f.c]
            val ux = b.x - a.x
            val uy = b.y - a.y
            val uz = b.z - a.z
            val vx = c.x - a.x
            val vy = c.y - a.y
            val vz = c.z - a.z
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            assertTrue(abs(nx) + abs(ny) + abs(nz) > 0)
            volumeSeis += a.x * nx + a.y * ny + a.z * nz
            edge(f.a, f.b)
            edge(f.b, f.c)
            edge(f.c, f.a)
        }
        assertTrue(forma.faces.size > 100)
        assertTrue(volumeSeis > 0)
        assertTrue(arestas.values.all { it == 2 })
        assertEquals(forma.vertices.size, forma.vertices.distinct().size)
    }

    @Test
    fun alturaAplicadaUmaVezNosTresEixos() {
        val altura = 80.0
        val mm = MotorVisual.reconstruir(vistas, alturaMm = altura)
        assertEquals(altura, mm.vertices.maxOf { it.y } - mm.vertices.minOf { it.y }, 1e-8)
        assertNull(forma.alturaMm)
        assertEquals(altura, mm.alturaMm!!, 0.0)
        val fator = altura / (forma.vertices.maxOf { it.y } - forma.vertices.minOf { it.y })
        forma.vertices.zip(mm.vertices).forEach { (a, b) ->
            assertEquals(a.x * fator, b.x, 1e-8)
            assertEquals(a.z * fator, b.z, 1e-8)
        }
        assertEquals(forma.faces, mm.faces)
    }

    @Test
    fun cancelamentoTemPontosDeParadaSemResultadosParciais() {
        var chamadas = 0
        assertThrows(InterruptedException::class.java) {
            MotorVisual.reconstruir(
                vistas,
                verificarCancelamento = { if (++chamadas == 25) throw InterruptedException() },
            )
        }
        assertEquals(25, chamadas)
    }

    private fun bytes(escrever: (ByteArrayOutputStream) -> Unit): ByteArray =
        ByteArrayOutputStream().also(escrever).toByteArray()

    @Test
    fun objEStlContemMesmosTriangulosEIndices() {
        val obj = String(bytes { MotorVisual.escreverObj(forma, it) }, Charsets.US_ASCII).lines()
        assertEquals(forma.vertices.size, obj.count { it.startsWith("v ") })
        assertEquals(forma.faces.size, obj.count { it.startsWith("f ") })
        assertEquals(
            forma.faces.map { "f ${it.a+1} ${it.b+1} ${it.c+1}" },
            obj.filter { it.startsWith("f ") },
        )
        val stl = bytes { MotorVisual.escreverStl(forma, it) }
        val b = ByteBuffer.wrap(stl).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(84 + 50 * forma.faces.size, stl.size)
        assertEquals(forma.faces.size, b.getInt(80))
        b.position(84)
        for (f in forma.faces) {
            val nx = b.float.toDouble()
            val ny = b.float.toDouble()
            val nz = b.float.toDouble()
            assertEquals(1.0, sqrt(nx * nx + ny * ny + nz * nz), 1e-6)
            for (j in listOf(f.a, f.b, f.c)) {
                val p = forma.vertices[j]
                assertEquals(p.x, b.float.toDouble(), 1e-6)
                assertEquals(p.y, b.float.toDouble(), 1e-6)
                assertEquals(p.z, b.float.toDouble(), 1e-6)
            }
            assertEquals(0, b.short.toInt())
        }
    }

    @Test
    fun glbUsaMetrosQuandoAlturaFoiCalibrada() {
        val mm = MotorVisual.reconstruir(vistas, alturaMm = 80.0)
        val glb = bytes { MotorVisual.escreverGlb(mm, it) }
        val b = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546c67, b.int)
        assertEquals(2, b.int)
        assertEquals(glb.size, b.int)
        val jsonSize = b.int
        assertEquals(0x4e4f534a, b.int)
        val json = ByteArray(jsonSize).also { b.get(it) }.toString(Charsets.UTF_8)
        assertTrue(json.contains("coordenadas em metros"))
        assertEquals(12 * (mm.vertices.size + mm.faces.size), b.int)
        assertEquals(0x004e4942, b.int)
        for (p in mm.vertices) {
            assertEquals(p.x / 1000, b.float.toDouble(), 1e-7)
            assertEquals(p.y / 1000, b.float.toDouble(), 1e-7)
            assertEquals(p.z / 1000, b.float.toDouble(), 1e-7)
        }
        for (f in mm.faces) {
            assertEquals(f.a, b.int)
            assertEquals(f.b, b.int)
            assertEquals(f.c, b.int)
        }
        assertFalse(b.hasRemaining())
    }

    @Test
    fun exemploReprodutivelEIndependenteDaOrdemDeLeitura() {
        val segunda = MotorVisual.exemploSintetico(8, 192)
        assertTrue(
            vistas.zip(segunda).all { (a, b) ->
                a.anguloGraus == b.anguloGraus && a.pixels.contentEquals(b.pixels)
            }
        )
        assertEquals(forma, MotorVisual.reconstruir(segunda.reversed()))
    }
}
