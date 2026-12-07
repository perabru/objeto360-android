package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.MotorVisual
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class ObjGeometryTest {
    @Test fun leModeloGeradoPeloMotor() {
        val modelo = MotorVisual.reconstruir(MotorVisual.exemploSintetico(8,96),24)
        val destino = ByteArrayOutputStream()
        MotorVisual.escreverObj(modelo,destino)
        val lido = ObjGeometry.read(destino.toString("US-ASCII").reader())
        assertEquals(modelo.vertices.size,lido.sourceVertices)
        assertEquals(modelo.faces.size,lido.triangles)
        assertEquals(modelo.faces.size*3,lido.drawCount)
        assertTrue(lido.verticesAndNormals.all { it.isFinite() && abs(it) <= 1.00001f })
    }
    @Test fun triangulaQuadComIndicesNegativosESufixos() {
        val obj = """v 10 20 30
            |v 12 20 30
            |v 12 22 30
            |v 10 22 30
            |f -4//1 -3//1 -2//1 -1//1 # quadrado
        """.trimMargin()
        val lido = ObjGeometry.read(obj.reader())
        assertEquals(2,lido.triangles)
        assertArrayEquals(floatArrayOf(-1f,-1f,0f,0f,0f,1f),lido.verticesAndNormals.take(6).toFloatArray(),0.0001f)
    }
    @Test fun rejeitaFaceComIndiceZeroOuInexistente() {
        for (index in listOf(0,4,-4)) {
            val input = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 $index"
            assertThrows(IllegalArgumentException::class.java) { ObjGeometry.read(input.reader()) }
        }
    }
    @Test fun limitaQuantidadeDeFaces() {
        val input = "v 0 0 0\nv 1 0 0\nv 0 1 0\nv 0 0 1\nf 1 2 3 4"
        assertThrows(IllegalArgumentException::class.java) { ObjGeometry.read(input.reader(),maxTriangles = 1) }
    }
    @Test fun centralizaNuvemDePontosSemFace() {
        val lido = ObjGeometry.read("v 2 3 4\nv 2 3 4".reader())
        assertEquals(2,lido.drawCount)
        assertArrayEquals(floatArrayOf(0f,0f,0f,0f,0f,1f),lido.verticesAndNormals.take(6).toFloatArray(),0.0001f)
    }
}
