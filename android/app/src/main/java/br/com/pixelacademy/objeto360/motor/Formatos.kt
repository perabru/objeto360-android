package br.com.pixelacademy.objeto360.motor

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

internal object Formatos {
    private fun validar(m: Malha) {
        require(m.vertices.size >= 3 && m.faces.isNotEmpty()) {
            "A malha precisa conter vértices e faces."
        }
        require(
            m.vertices.all {
                it.x.toFloat().isFinite() && it.y.toFloat().isFinite() && it.z.toFloat().isFinite()
            }
        ) {
            "A malha contém uma coordenada inválida."
        }
        require(
            m.faces.all {
                it.a in m.vertices.indices &&
                    it.b in m.vertices.indices &&
                    it.c in m.vertices.indices &&
                    it.a != it.b &&
                    it.a != it.c &&
                    it.b != it.c
            }
        ) {
            "A malha contém índice de face inválido."
        }
    }

    fun obj(m: Malha, saida: OutputStream) {
        validar(m)
        val texto = saida.bufferedWriter(Charsets.US_ASCII)
        val unidade = if (m.alturaMm == null) "relativa" else "mm"
        texto.append("# Objeto360 | unidade: ").append(unidade).append('\n')
        for (v in m.vertices) texto.append("v ${v.x} ${v.y} ${v.z}\n")
        for (f in m.faces) texto.append("f ${f.a+1} ${f.b+1} ${f.c+1}\n")
        texto.flush()
    }

    fun stl(m: Malha, saida: OutputStream) {
        validar(m)
        val dest = saida.buffered()
        val cabecalho = ByteArray(80)
        val legenda =
            if (m.alturaMm == null) "Objeto360 | escala relativa"
            else "Objeto360 | coordenadas em mm"
        legenda.toByteArray(Charsets.US_ASCII).copyInto(cabecalho)
        dest.write(cabecalho)
        val registro = ByteBuffer.allocate(50).order(ByteOrder.LITTLE_ENDIAN)
        registro.putInt(m.faces.size)
        dest.write(registro.array(), 0, 4)
        for (f in m.faces) {
            val a = m.vertices[f.a]
            val b = m.vertices[f.b]
            val c = m.vertices[f.c]
            val ux = b.x - a.x
            val uy = b.y - a.y
            val uz = b.z - a.z
            val vx = c.x - a.x
            val vy = c.y - a.y
            val vz = c.z - a.z
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val norma = sqrt(nx * nx + ny * ny + nz * nz)
            require(norma > 0.0 && norma.isFinite()) { "A malha contém triângulo degenerado." }
            registro.clear()
            registro
                .putFloat((nx / norma).toFloat())
                .putFloat((ny / norma).toFloat())
                .putFloat((nz / norma).toFloat())
            fun ponto(p: Ponto3D) {
                registro.putFloat(p.x.toFloat()).putFloat(p.y.toFloat()).putFloat(p.z.toFloat())
            }
            ponto(a)
            ponto(b)
            ponto(c)
            registro.putShort(0)
            dest.write(registro.array())
        }
        dest.flush()
    }

    fun glb(m: Malha, saida: OutputStream) {
        validar(m)
        val escala = if (m.alturaMm == null) 1.0 else 0.001
        val nota =
            if (m.alturaMm == null) "relativa; 1 unidade de exibicao por metro glTF"
            else "altura calibrada; coordenadas em metros"
        fun coords(p: Ponto3D) =
            floatArrayOf(
                (p.x * escala).toFloat(),
                (p.y * escala).toFloat(),
                (p.z * escala).toFloat(),
            )
        val minimos = coords(m.vertices.first())
        val maximos = minimos.copyOf()
        for (p in m.vertices) {
            val xyz = coords(p)
            for (i in 0..2) {
                minimos[i] = minOf(minimos[i], xyz[i])
                maximos[i] = maxOf(maximos[i], xyz[i])
            }
        }
        val verticesBytes = m.vertices.size * 12
        val indicesBytes = m.faces.size * 12
        val binSize = verticesBytes + indicesBytes
        val json =
            """{
          "asset":{"version":"2.0","generator":"Objeto360"},"scene":0,"scenes":[{"nodes":[0]}],
          "nodes":[{"mesh":0}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1,"mode":4}]}],
          "extras":{"escala":"$nota"},"buffers":[{"byteLength":$binSize}],
          "bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":$verticesBytes,"target":34962},
          {"buffer":0,"byteOffset":$verticesBytes,"byteLength":$indicesBytes,"target":34963}],
          "accessors":[{"bufferView":0,"componentType":5126,"count":${m.vertices.size},"type":"VEC3",
          "min":[${minimos.joinToString(",")}],"max":[${maximos.joinToString(",")}]},
          {"bufferView":1,"componentType":5125,"count":${m.faces.size*3},"type":"SCALAR"}]}
        """
                .trim()
                .toByteArray(Charsets.UTF_8)
        val jsonSize = (json.size + 3) and -4
        val dest = saida.buffered()
        val palavra = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        fun int32(x: Int) {
            palavra.putInt(0, x)
            dest.write(palavra.array())
        }
        int32(0x46546C67)
        int32(2)
        int32(12 + 8 + jsonSize + 8 + binSize)
        int32(jsonSize)
        int32(0x4E4F534A)
        dest.write(json)
        repeat(jsonSize - json.size) { dest.write(0x20) }
        int32(binSize)
        int32(0x004E4942)
        for (p in m.vertices) for (v in coords(p)) int32(v.toRawBits())
        for (f in m.faces) {
            int32(f.a)
            int32(f.b)
            int32(f.c)
        }
        dest.flush()
    }
}
