package br.com.pixelacademy.objeto360.motor

import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Pixels ARGB opacos, por linha, já orientados e com o mesmo recorte em todas as vistas. */
data class Vista(val anguloGraus: Double, val largura: Int, val altura: Int, val pixels: IntArray)

data class Mascara(
    val anguloGraus: Double,
    val largura: Int,
    val altura: Int,
    val pixels: BooleanArray,
)

data class Ponto3D(val x: Double, val y: Double, val z: Double)

data class Triangulo(val a: Int, val b: Int, val c: Int)

data class Malha(val vertices: List<Ponto3D>, val faces: List<Triangulo>, val alturaMm: Double?)

object MotorVisual {
    private fun canal(cor: Int, deslocamento: Int) = (cor ushr deslocamento) and 255

    private fun distancia2(cor: Int, r: Int, g: Int, b: Int): Int {
        val dr = canal(cor, 16) - r
        val dg = canal(cor, 8) - g
        val db = canal(cor, 0) - b
        return dr * dr + dg * dg + db * db
    }

    private fun conferirDimensoes(largura: Int, altura: Int, quantidade: Int) {
        require(largura in 16..2048 && altura in 16..2048 && quantidade == largura * altura) {
            "Cada vista deve ter entre 16 e 2048 pixels por lado e uma cor ou máscara por pixel."
        }
    }

    fun segmentar(vista: Vista, tolerancia: Int = 48): Mascara {
        val (angulo, largura, altura, pixels) = vista
        conferirDimensoes(largura, altura, pixels.size)
        require(angulo.isFinite()) { "Informe um ângulo finito para cada vista." }
        require(tolerancia in 1..255) { "A tolerância precisa ficar entre 1 e 255." }
        val lado = (min(largura, altura) / 16).coerceIn(2, 12)
        val amostra = ArrayList<Int>(4 * lado * lado)
        for (y0 in listOf(0, altura - lado)) for (x0 in listOf(0, largura - lado)) {
            for (y in y0 until y0 + lado) for (x in x0 until x0 + lado) {
                amostra.add(pixels[y * largura + x])
            }
        }
        // A mediana por canal diminui a influência de pequenos ruídos de compressão.
        fun mediana(shift: Int) = amostra.map { canal(it, shift) }.sorted()[amostra.size / 2]
        val r = mediana(16)
        val g = mediana(8)
        val b = mediana(0)
        val limiteFundo = tolerancia.coerceIn(24, 64)
        val extremos = amostra.count { distancia2(it, r, g, b) > limiteFundo * limiteFundo }
        require(extremos <= amostra.size / 10) {
            "O fundo varia nos cantos da vista de ${angulo.toInt()}°. Use fundo uniforme e luz difusa."
        }
        val pretoBranco =
            BooleanArray(pixels.size) { i ->
                distancia2(pixels[i], r, g, b) > tolerancia * tolerancia
            }
        val mascara = Mascara(angulo, largura, altura, pretoBranco)
        conferirMascara(mascara)
        return mascara
    }

    private fun conferirMascara(m: Mascara) {
        conferirDimensoes(m.largura, m.altura, m.pixels.size)
        require(m.anguloGraus.isFinite()) { "Uma vista tem ângulo inválido." }
        val area = m.pixels.count { it }
        require(area >= max(8, m.pixels.size / 200)) {
            "Silhueta vazia ou pequena em ${m.anguloGraus.toInt()}°. Confira o contraste e a tolerância."
        }
        require(area <= m.pixels.size * 0.85) {
            "A máscara ocupa quase todo o quadro em ${m.anguloGraus.toInt()}°. Confira o fundo."
        }
        val bordaHorizontal =
            (0 until m.largura).any { m.pixels[it] || m.pixels[(m.altura - 1) * m.largura + it] }
        val bordaVertical =
            (0 until m.altura).any {
                m.pixels[it * m.largura] || m.pixels[it * m.largura + m.largura - 1]
            }
        require(!bordaHorizontal && !bordaVertical) {
            "A silhueta toca a borda em ${m.anguloGraus.toInt()}°. Enquadre a peça inteira com margem."
        }
    }

    fun reconstruir(
        vistas: List<Vista>,
        resolucao: Int = 40,
        tolerancia: Int = 48,
        alturaMm: Double? = null,
        verificarCancelamento: () -> Unit = {},
    ): Malha {
        require(vistas.size in 8..64) { "Use entre 8 e 64 vistas ao redor da peça." }
        val mascaras =
            vistas.map {
                verificarCancelamento()
                segmentar(it, tolerancia)
            }
        return reconstruirMascaras(mascaras, resolucao, alturaMm, verificarCancelamento)
    }

    /** X à direita e Y para cima. A 0°, +Z aponta para a câmera. A 90°, +Z aparece à direita. */
    fun reconstruirMascaras(
        mascaras: List<Mascara>,
        resolucao: Int = 40,
        alturaMm: Double? = null,
        verificarCancelamento: () -> Unit = {},
    ): Malha {
        require(mascaras.size in 8..64) { "Use entre 8 e 64 vistas ao redor da peça." }
        val ordem = mascaras.map { ((it.anguloGraus % 360.0) + 360.0) % 360.0 }.sorted()
        for (i in ordem.indices) {
            val proximo = if (i == ordem.lastIndex) ordem.first() + 360.0 else ordem[i + 1]
            require(proximo - ordem[i] in 1.0..60.0) {
                "Distribua os ângulos pela volta completa. Evite vistas repetidas e lacunas maiores que 60°."
            }
        }
        return esculpir(mascaras, List(mascaras.size) { 0.0 }, resolucao, alturaMm, verificarCancelamento)
    }

    /** Projeção ortográfica para vistas livres. Elevação é a inclinação da linha de visão da câmera. */
    internal fun reconstruirParcial(mascaras: List<Mascara>, elevacoes: List<Double>, resolucao: Int): Malha {
        require(mascaras.size in 2..64 && elevacoes.size == mascaras.size)
        require(elevacoes.all { it.isFinite() && abs(it) < 80.0 })
        return esculpir(mascaras, elevacoes, resolucao, null) {}
    }

    private fun esculpir(
        mascaras: List<Mascara>, elevacoes: List<Double>, resolucao: Int, alturaMm: Double?,
        verificarCancelamento: () -> Unit,
    ): Malha {
        require(resolucao in 16..72) { "Use resolução entre 16 e 72 células por eixo." }
        require(alturaMm == null || (alturaMm.isFinite() && alturaMm in 0.001..1_000_000.0)) {
            "Informe altura física entre 0,001 e 1.000.000 mm, ou deixe a escala relativa."
        }
        val largura = mascaras.first().largura
        val altura = mascaras.first().altura
        val cx = largura / 2.0
        val cy = altura / 2.0
        var alcance = 0.0
        for (m in mascaras) {
            verificarCancelamento()
            conferirMascara(m)
            require(m.largura == largura && m.altura == altura) {
                "Aplique o mesmo recorte e orientação em todas as vistas."
            }
            for (i in m.pixels.indices) if (m.pixels[i]) {
                alcance =
                    max(alcance, max(abs(i % largura + 0.5 - cx), abs(i / largura + 0.5 - cy)))
            }
        }
        // Uma única origem, um único passo físico e a mesma escala para todas as projeções.
        val angulos = mascaras.map { ((it.anguloGraus % 360.0) + 360.0) % 360.0 }
        val elevCos = elevacoes.map { cos(it * PI / 180.0) }
        val elevSin = elevacoes.map { sin(it * PI / 180.0) }
        val horizontais = elevacoes.all { it == 0.0 }
        val cossenos = angulos.map { cos(it * PI / 180.0) }
        val senos = angulos.map { sin(it * PI / 180.0) }
        // sqrt(2) é limite conservador para eixos diagonais em séries sem vista exatamente a 0°.
        val raio = (alcance + 1.0) * 1.415
        val n = resolucao
        val centros = DoubleArray(n) { ((it + 0.5) * 2.0 / n - 1.0) * raio }
        val ocupada = BooleanArray(n * n * n)
        for (y in 0 until n) {
            verificarCancelamento()
            val linha = floor(cy - centros[y]).toInt()
            if (horizontais && linha !in 0 until altura) continue
            for (z in 0 until n) for (x in 0 until n) {
                var dentro = true
                for (j in mascaras.indices) {
                    val u = floor(cx + centros[x] * cossenos[j] + centros[z] * senos[j]).toInt()
                    val v = if (horizontais) linha else {
                        val pertoDaCamera = centros[z] * cossenos[j] - centros[x] * senos[j]
                        floor(cy - centros[y] * elevCos[j] - pertoDaCamera * elevSin[j]).toInt()
                    }
                    if (u !in 0 until largura || v !in 0 until altura || !mascaras[j].pixels[v * largura + u]) {
                        dentro = false
                        break
                    }
                }
                ocupada[(y * n + z) * n + x] = dentro
            }
        }
        require(ocupada.any { it }) {
            "As silhuetas não se cruzam. Confira ângulos, posição e recorte."
        }
        return superficie(ocupada, n, alturaMm, verificarCancelamento)
    }

    private fun superficie(
        ocupada: BooleanArray,
        n: Int,
        alturaMm: Double?,
        checar: () -> Unit,
    ): Malha {
        val lado = n + 1
        val indices = IntArray(lado * lado * lado) { -1 }
        val pontos = ArrayList<Ponto3D>()
        val faces = ArrayList<Triangulo>()
        fun vertice(x: Int, y: Int, z: Int): Int {
            val k = (y * lado + z) * lado + x
            if (indices[k] < 0) {
                indices[k] = pontos.size
                pontos.add(Ponto3D(2.0 * x / n - 1.0, 2.0 * y / n - 1.0, 2.0 * z / n - 1.0))
            }
            return indices[k]
        }
        fun cheia(x: Int, y: Int, z: Int) =
            x in 0 until n && y in 0 until n && z in 0 until n && ocupada[(y * n + z) * n + x]
        // Deslocamentos nos seis sentidos e quatro cantos da face em ordem externa.
        val vizinhos =
            arrayOf(
                intArrayOf(-1, 0, 0),
                intArrayOf(1, 0, 0),
                intArrayOf(0, -1, 0),
                intArrayOf(0, 1, 0),
                intArrayOf(0, 0, -1),
                intArrayOf(0, 0, 1),
            )
        val cantos =
            arrayOf(
                intArrayOf(0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0),
                intArrayOf(1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1),
                intArrayOf(0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1),
                intArrayOf(0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0),
                intArrayOf(0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0),
                intArrayOf(0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1),
            )
        for (y in 0 until n) {
            checar()
            for (z in 0 until n) for (x in 0 until n) {
                if (!cheia(x, y, z)) continue
                for (f in vizinhos.indices) {
                    val d = vizinhos[f]
                    if (cheia(x + d[0], y + d[1], z + d[2])) continue
                    val q = cantos[f]
                    fun canto(i: Int) = vertice(x + q[i * 3], y + q[i * 3 + 1], z + q[i * 3 + 2])
                    val a = canto(0)
                    val b = canto(1)
                    val c = canto(2)
                    val d4 = canto(3)
                    faces.add(Triangulo(a, b, c))
                    faces.add(Triangulo(a, c, d4))
                }
            }
        }
        if (alturaMm == null) return Malha(pontos, faces, null)
        val fator = alturaMm / (pontos.maxOf { it.y } - pontos.minOf { it.y })
        return Malha(
            pontos.map { Ponto3D(it.x * fator, it.y * fator, it.z * fator) },
            faces,
            alturaMm,
        )
    }

    /**
     * Projeta duas caixas assimétricas sobre fundo claro, independentes da grade do reconstrutor.
     */
    fun exemploSintetico(numeroVistas: Int = 12, tamanho: Int = 96): List<Vista> {
        require(numeroVistas in 8..64 && tamanho in 32..1024) {
            "Use 8 a 64 vistas de 32 a 1024 pixels."
        }
        return List(numeroVistas) { i ->
            val graus = i * 360.0 / numeroVistas
            val c = cos(graus * PI / 180.0)
            val s = sin(graus * PI / 180.0)
            val pixels = IntArray(tamanho * tamanho) { 0xffededdf.toInt() }
            fun caixa(
                x: Double,
                z: Double,
                rx: Double,
                rz: Double,
                base: Double,
                topo: Double,
                cor: Int,
            ) {
                val centro = x * c + z * s
                val meio = rx * abs(c) + rz * abs(s)
                for (v in 0 until tamanho) for (u in 0 until tamanho) {
                    val px = (u + 0.5) / tamanho - 0.5
                    val py = 0.5 - (v + 0.5) / tamanho
                    if (py in base..topo && abs(px - centro) <= meio) pixels[v * tamanho + u] = cor
                }
            }
            caixa(0.0, 0.0, 0.255, 0.16, -0.26, 0.0, 0xff264c70.toInt())
            caixa(0.10, 0.06, 0.10, 0.07, 0.0, 0.26, 0xffa34524.toInt())
            Vista(graus, tamanho, tamanho, pixels)
        }
    }

    fun escreverObj(malha: Malha, saida: OutputStream) = Formatos.obj(malha, saida)

    fun escreverStl(malha: Malha, saida: OutputStream) = Formatos.stl(malha, saida)

    fun escreverGlb(malha: Malha, saida: OutputStream) = Formatos.glb(malha, saida)
}
