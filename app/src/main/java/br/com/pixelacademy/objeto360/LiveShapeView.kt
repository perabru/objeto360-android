package br.com.pixelacademy.objeto360

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import br.com.pixelacademy.objeto360.motor.Malha
import kotlin.math.cos
import kotlin.math.sin

/** Miniatura ortográfica da malha corrente, desenhada uma vez a cada atualização de geometria. */
class LiveShapeView(context: Context) : View(context) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = Path()
    private var shape: Malha? = null
    private var rendered: Bitmap? = null

    fun show(value: Malha?) {
        if (shape === value) return
        shape = value
        rendered = null
        contentDescription = value?.let { "Prévia 3D da peça, ${it.faces.size} triângulos" }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { rendered = null }

    override fun onDraw(canvas: Canvas) {
        val mesh = shape ?: return
        if (width == 0 || height == 0) return
        val cached = rendered ?: drawMesh(mesh).also { rendered = it }
        canvas.drawBitmap(cached, 0f, 0f, null)
    }

    private fun drawMesh(mesh: Malha): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (mesh.faces.isEmpty()) return result
        val surface = Canvas(result)
        val yaw = .55
        val tilt = .32
        val x = FloatArray(mesh.vertices.size)
        val y = FloatArray(x.size)
        val z = FloatArray(x.size)
        mesh.vertices.forEachIndexed { i, p ->
            val depth = p.z * cos(yaw) - p.x * sin(yaw)
            x[i] = (p.x * cos(yaw) + p.z * sin(yaw)).toFloat()
            y[i] = (-p.y * cos(tilt) + depth * sin(tilt)).toFloat()
            z[i] = (p.y * sin(tilt) + depth * cos(tilt)).toFloat()
        }
        val x0 = x.minOrNull() ?: return result
        val x1 = x.maxOrNull() ?: return result
        val y0 = y.minOrNull() ?: return result
        val y1 = y.maxOrNull() ?: return result
        val scale = minOf(width / (x1-x0).coerceAtLeast(.01f), height / (y1-y0).coerceAtLeast(.01f)) * .83f
        for (i in x.indices) {
            x[i] = width/2f + (x[i]-(x0+x1)/2f)*scale
            y[i] = height/2f + (y[i]-(y0+y1)/2f)*scale
        }
        val visible = mesh.faces.filter { f ->
            (x[f.b]-x[f.a])*(y[f.c]-y[f.a]) - (x[f.c]-x[f.a])*(y[f.b]-y[f.a]) < 0
        }.sortedBy { z[it.a] + z[it.b] + z[it.c] }
        for (f in visible) {
            val a = mesh.vertices[f.a]; val b = mesh.vertices[f.b]; val c = mesh.vertices[f.c]
            val ux=b.x-a.x; val uy=b.y-a.y; val uz=b.z-a.z
            val vx=c.x-a.x; val vy=c.y-a.y; val vz=c.z-a.z
            val nx=uy*vz-uz*vy; val ny=uz*vx-ux*vz; val nz=ux*vy-uy*vx
            val norm = kotlin.math.sqrt(nx*nx+ny*ny+nz*nz).coerceAtLeast(1e-10)
            val light = ((-nx*.4 + ny*.73 + nz*.54)/norm).coerceIn(-1.0,1.0)
            val t = (.5 + .5 * light)
            pen.color = Color.rgb((85+120*t).toInt(), (85+55*t).toInt(), (206+49*t).toInt())
            pen.style = Paint.Style.FILL_AND_STROKE
            pen.strokeWidth = .6f
            face.reset()
            face.moveTo(x[f.a], y[f.a]); face.lineTo(x[f.b], y[f.b]); face.lineTo(x[f.c], y[f.c]); face.close()
            surface.drawPath(face, pen)
        }
        return result
    }
}
