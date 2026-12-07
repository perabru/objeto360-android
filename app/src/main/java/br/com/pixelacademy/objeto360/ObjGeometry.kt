package br.com.pixelacademy.objeto360

import java.io.Reader
import kotlin.math.max
import kotlin.math.sqrt

data class ObjMesh(val verticesAndNormals: FloatArray, val sourceVertices: Int, val triangles: Int) {
    val drawCount get() = verticesAndNormals.size / 6
}

/** Leitor offline de OBJ ASCII. As f do projeto são triângulos ou polígonos convexos. */
object ObjGeometry {
    private val whitespace = Regex("\\s+")
    fun read(reader: Reader, maxVertices: Int = 300_000, maxTriangles: Int = 180_000): ObjMesh {
        val vertices = ArrayList<FloatArray>()
        val triangles = ArrayList<IntArray>()
        val low = FloatArray(3) { Float.POSITIVE_INFINITY }
        val high = FloatArray(3) { Float.NEGATIVE_INFINITY }
        reader.buffered().forEachLine { raw ->
            require(raw.length <= 262144) { "Uma linha ultrapassa o limite da prévia." }
            val line = raw.substringBefore('#').trim()
            if (line.startsWith("v ") || line.startsWith("v\t")) {
                val parts = line.split(whitespace)
                require(parts.size >= 4 && vertices.size < maxVertices) { "Vértice inválido ou limite de prévia alcançado." }
                val p = FloatArray(3) { i -> parts[i + 1].toFloat().also { require(it.isFinite()) { "Coordenada não finita." } } }
                for (i in 0..2) { low[i] = minOf(low[i], p[i]); high[i] = max(high[i], p[i]) }
                vertices.add(p)
            } else if (line.startsWith("f ") || line.startsWith("f\t")) {
                val fields = line.split(whitespace).drop(1)
                require(fields.size >= 3 && fields.size - 2 <= maxTriangles - triangles.size) { "Face inválida ou limite de prévia alcançado." }
                val face = fields.map {
                    val rawIndex = it.substringBefore('/').toInt()
                    val index = if (rawIndex > 0) rawIndex - 1 else vertices.size + rawIndex
                    require(rawIndex != 0 && index in vertices.indices) { "Índice de face fora da lista de vértices." }
                    index
                }
                for (i in 1 until face.lastIndex) triangles.add(intArrayOf(face[0], face[i], face[i + 1]))
            }
        }
        require(vertices.isNotEmpty()) { "O OBJ não possui vértices legíveis." }
        val center = DoubleArray(3) { (low[it].toDouble() + high[it]) / 2.0 }
        val span = (0..2).maxOf { high[it].toDouble() - low[it] }
        val scale = if (span > 0.0) 2.0 / span else 1.0
        vertices.forEach { p -> for (i in 0..2) p[i] = ((p[i] - center[i]) * scale).toFloat() }
        val packed = FloatArray((if (triangles.isEmpty()) vertices.size else triangles.size * 3) * 6)
        var offset = 0
        fun emit(p: FloatArray, nx: Float, ny: Float, nz: Float) {
            for (v in p) packed[offset++] = v
            packed[offset++] = nx; packed[offset++] = ny; packed[offset++] = nz
        }
        for (t in triangles) {
            val a = vertices[t[0]]; val b = vertices[t[1]]; val c = vertices[t[2]]
            val ux = b[0]-a[0]; val uy = b[1]-a[1]; val uz = b[2]-a[2]
            val vx = c[0]-a[0]; val vy = c[1]-a[1]; val vz = c[2]-a[2]
            val nx = uy*vz-uz*vy; val ny = uz*vx-ux*vz; val nz = ux*vy-uy*vx
            val n = sqrt(nx*nx + ny*ny + nz*nz).takeIf { it > 0f } ?: 1f
            for (point in t) emit(vertices[point], nx/n, ny/n, nz/n)
        }
        if (triangles.isEmpty()) for (p in vertices) emit(p, 0f, 0f, 1f)
        return ObjMesh(packed, vertices.size, triangles.size)
    }
}
