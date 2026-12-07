package br.com.pixelacademy.objeto360

import android.content.Context
import android.opengl.GLES20.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MeshView(context: Context, mesh: ObjMesh) : GLSurfaceView(context) {
    private val scene = MeshRenderer(mesh)
    private var lastX = 0f
    private var lastY = 0f
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val factor = detector.scaleFactor
            queueEvent { scene.zoom = (scene.zoom * factor).coerceIn(.45f, 3.8f) }
            requestRender()
            return true
        }
    })
    init {
        setEGLContextClientVersion(2)
        setRenderer(scene)
        renderMode = RENDERMODE_WHEN_DIRTY
        contentDescription = "Modelo tridimensional. Arraste para girar e use dois dedos para aproximar."
    }
    fun girar(graus: Float) {
        queueEvent { scene.yaw += graus }
        requestRender()
    }
    fun aproximar(fator: Float) {
        queueEvent { scene.zoom = (scene.zoom * fator).coerceIn(.45f,3.8f) }
        requestRender()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        pinch.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_MOVE && event.pointerCount == 1) {
            val dx = (event.x-lastX) * .55f
            val dy = (event.y-lastY) * .55f
            queueEvent { scene.yaw += dx; scene.pitch = (scene.pitch + dy).coerceIn(-88f, 88f) }
            requestRender()
        }
        lastX = event.x; lastY = event.y
        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
        return true
    }
    override fun performClick(): Boolean = super.performClick()
}

private class MeshRenderer(private val mesh: ObjMesh) : GLSurfaceView.Renderer {
    var yaw = 25f
    var pitch = 12f
    var zoom = 1f
    private val buffer = ByteBuffer.allocateDirect(mesh.verticesAndNormals.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(mesh.verticesAndNormals); position(0) }
    private val projection = FloatArray(16)
    private val rotation = FloatArray(16)
    private val transform = FloatArray(16)
    private var program = 0
    private var positionAttr = 0
    private var normalAttr = 0
    private var mvpUniform = 0
    private var rotationUniform = 0
    private fun shader(type: Int, source: String): Int = glCreateShader(type).also {
        glShaderSource(it, source); glCompileShader(it)
    }
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vert = shader(GL_VERTEX_SHADER, """
            attribute vec3 pos;
            attribute vec3 norm;
            uniform mat4 mvp;
            uniform mat4 model;
            varying float light;
            void main() {
                gl_Position = mvp * vec4(pos, 1.0);
                gl_PointSize = 3.0;
                vec3 n = mat3(model) * norm;
                light = 0.26 + 0.74 * abs(dot(normalize(n + vec3(0.00001)), normalize(vec3(0.4,0.6,1.0))));
            }
        """.trimIndent())
        val frag = shader(GL_FRAGMENT_SHADER, """
            precision mediump float;
            varying float light;
            void main() { gl_FragColor = vec4(mix(vec3(0.28,0.40,0.99), vec3(0.78,0.40,1.0), light) * (0.42 + 0.58 * light), 1.0); }
        """.trimIndent())
        program = glCreateProgram()
        glAttachShader(program, vert); glAttachShader(program, frag); glLinkProgram(program)
        glDeleteShader(vert); glDeleteShader(frag)
        positionAttr = glGetAttribLocation(program, "pos"); normalAttr = glGetAttribLocation(program, "norm")
        mvpUniform = glGetUniformLocation(program, "mvp"); rotationUniform = glGetUniformLocation(program, "model")
        glEnable(GL_DEPTH_TEST)
        glClearColor(.062f,.054f,.12f,1f)
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        glViewport(0,0,width,height)
        val ratio = width.toFloat()/height.coerceAtLeast(1)
        val h = if (ratio < 1) 1.8f/ratio.coerceAtLeast(.01f) else 1.8f
        val w = h*ratio
        Matrix.orthoM(projection,0,-w,w,-h,h,-10f,10f)
    }
    override fun onDrawFrame(gl: GL10?) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        Matrix.setIdentityM(rotation,0)
        Matrix.rotateM(rotation,0,pitch,1f,0f,0f)
        Matrix.rotateM(rotation,0,yaw,0f,1f,0f)
        Matrix.scaleM(rotation,0,zoom,zoom,zoom)
        Matrix.multiplyMM(transform,0,projection,0,rotation,0)
        glUseProgram(program)
        glUniformMatrix4fv(mvpUniform,1,false,transform,0)
        glUniformMatrix4fv(rotationUniform,1,false,rotation,0)
        buffer.position(0); glVertexAttribPointer(positionAttr,3,GL_FLOAT,false,24,buffer)
        buffer.position(3); glVertexAttribPointer(normalAttr,3,GL_FLOAT,false,24,buffer)
        glEnableVertexAttribArray(positionAttr); glEnableVertexAttribArray(normalAttr)
        glDrawArrays(if (mesh.triangles > 0) GL_TRIANGLES else GL_POINTS,0,mesh.drawCount)
    }
}
