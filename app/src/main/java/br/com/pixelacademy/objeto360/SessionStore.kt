package br.com.pixelacademy.objeto360

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import br.com.pixelacademy.objeto360.motor.MotorVisual
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class ScanSession(
    val id: String = UUID.randomUUID().toString(),
    val synthetic: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    val photos: List<String?> = List(8) { null },
    val approved: Set<Int> = emptySet(),
    val index: Int = 0,
    val tolerance: Int = 48,
    val heightMm: Double? = null,
    val model: String? = null,
    val triangles: Int = 0
)
data class ScanState(val session: ScanSession, val busy: Boolean = false, val message: String = "")
data class Inspection(val photo: Bitmap, val mask: Bitmap?, val detail: String)

class SessionStore private constructor(context: Context) {
    companion object {
        @Volatile private var instance: SessionStore? = null
        fun get(context: Context): SessionStore = instance ?: synchronized(this) {
            instance ?: SessionStore(context.applicationContext).also { instance = it }
        }
    }
    private val app = context.applicationContext
    private val sessions = File(app.filesDir, "sessoes").apply { mkdirs() }
    private val models = File(app.filesDir, "modelos").apply { mkdirs() }
    private val prefs = app.getSharedPreferences("bancada", Context.MODE_PRIVATE)
    private val work = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val cancelFlag = AtomicBoolean(false)
    private val mutable: MutableLiveData<ScanState>
    val state: LiveData<ScanState> get() = mutable
    init {
        val prior = prefs.getString("atual", null)?.let { runCatching { read(it) }.getOrNull() }
        val current = prior ?: ScanSession().also { save(it); prefs.edit().putString("atual",it.id).apply() }
        mutable = MutableLiveData(ScanState(current))
    }
    private fun folder(id: String) = File(sessions, UUID.fromString(id).toString())
    private fun manifest(id: String) = AtomicFile(File(folder(id), "sessao.json"))
    private fun save(s: ScanSession) {
        folder(s.id).mkdirs()
        val parts = JSONArray()
        s.photos.forEach { parts.put(it ?: JSONObject.NULL) }
        val json = JSONObject().put("id",s.id).put("exemplo",s.synthetic).put("criada",s.created)
            .put("fotos",parts).put("confirmadas",JSONArray(s.approved.toList()))
            .put("indice",s.index).put("tolerancia",s.tolerance).put("altura",s.heightMm ?: JSONObject.NULL)
            .put("modelo",s.model ?: JSONObject.NULL).put("triangulos",s.triangles)
        val file = manifest(s.id)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: Exception) { file.failWrite(stream); throw e }
    }
    private fun read(id: String): ScanSession {
        val j = JSONObject(manifest(id).openRead().bufferedReader().use { it.readText() })
        val p = j.getJSONArray("fotos")
        val a = j.getJSONArray("confirmadas")
        return ScanSession(id,j.getBoolean("exemplo"),j.getLong("criada"),
            List(8) { if (p.isNull(it)) null else p.getString(it) }, (0 until a.length()).map { a.getInt(it) }.toSet(),
            j.getInt("indice"), j.getInt("tolerancia"), if (j.isNull("altura")) null else j.getDouble("altura"),
            if (j.isNull("modelo")) null else j.getString("modelo"),j.getInt("triangulos"))
    }
    fun history(): List<ScanSession> = sessions.listFiles().orEmpty().mapNotNull {
        runCatching { read(it.name) }.getOrNull()
    }.sortedByDescending { it.created }
    fun info(message: String) {
        val now = mutable.value ?: return
        mutable.value = now.copy(message = message)
    }
    private fun operate(progress: String, success: String, action: (ScanSession) -> ScanSession) {
        val before = mutable.value ?: return
        if (before.busy) return
        mutable.value = before.copy(busy = true, message = progress)
        work.execute {
            try {
                val after = action(before.session)
                if (after != before.session) save(after)
                prefs.edit().putString("atual", after.id).apply()
                main.post { mutable.value = ScanState(after, message = success) }
            } catch (e: Exception) {
                main.post { mutable.value = before.copy(busy = false, message = e.localizedMessage ?: "Falha ao concluir a operação.") }
            }
        }
    }
    fun select(index: Int) {
        require(index in 0..7)
        operate("Abrindo vista…","") { it.copy(index = index) }
    }
    fun resume(id: String) = operate("Abrindo sessão…","Sessão retomada.") { read(id) }
    fun start() = operate("Preparando bancada…","Sessão de captura aberta.") { ScanSession() }
    fun example() = operate("Gerando oito vistas sintéticas…","Exemplo sintético pronto. Confira as silhuetas e toque em Gerar modelo.") {
        val s = ScanSession(synthetic = true)
        val views = MotorVisual.exemploSintetico(8, VistaImagem.TAMANHO)
        check(views.size == 8)
        val names = views.mapIndexed { i, view ->
            require(kotlin.math.abs(view.anguloGraus - 45.0*i) < 0.01)
            MotorVisual.segmentar(view,s.tolerance)
            val bmp = VistaImagem.foto(view)
            try { storePhoto(s, i, bmp) } finally { bmp.recycle() }
        }
        s.copy(photos = names, approved = (0..7).toSet())
    }
    private fun storePhoto(s: ScanSession, index: Int, bitmap: Bitmap): String {
        val dir = folder(s.id).apply { mkdirs() }
        val file = File(dir, "vista-${index * 45}-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) { "Falha ao guardar a imagem." } }
        return file.name
    }
    fun receive(file: File) = operate("Preparando foto…","Compare a foto e a silhueta. Confirme a vista se o contorno estiver completo.") { s ->
        require(!s.synthetic) { "Abra uma sessão de captura para fotografar." }
        val bmp = try { VistaImagem.preparar(file) } finally { file.delete() }
        val name = try { storePhoto(s,s.index,bmp) } finally { bmp.recycle() }
        val updated = s.photos.toMutableList().also { it[s.index] = name }
        s.copy(photos = updated, approved = s.approved - s.index, model = null, triangles = 0)
    }
    private fun image(s: ScanSession, i: Int): Bitmap {
        val name = requireNotNull(s.photos[i]) { "Falta a foto de ${i*45}°." }
        return requireNotNull(BitmapFactory.decodeFile(File(folder(s.id),name).path)) { "Foto ausente na sessão." }
    }
    fun inspect(s: ScanSession): Inspection? {
        if (s.photos[s.index] == null) return null
        val bmp = image(s,s.index)
        return try {
            val mask = MotorVisual.segmentar(VistaImagem.vista(bmp,s.index*45),s.tolerance)
            val percent = 100 * mask.pixels.count { it } / mask.pixels.size
            Inspection(bmp,VistaImagem.silhueta(mask),"Objeto ocupa $percent% da imagem. O verde deve acompanhar o contorno inteiro.")
        } catch (e: IllegalArgumentException) { Inspection(bmp,null,e.localizedMessage ?: "Confira a iluminação e refaça a foto.") }
    }
    fun confirm() = operate("Conferindo silhueta…","Vista confirmada.") { s ->
        val bmp = image(s,s.index)
        try { MotorVisual.segmentar(VistaImagem.vista(bmp,s.index*45),s.tolerance) } finally { bmp.recycle() }
        val approved = s.approved + s.index
        val next = (1..8).map { (s.index+it)%8 }.firstOrNull { it !in approved } ?: s.index
        s.copy(approved = approved, index = next)
    }
    fun settings(tolerance: Int, heightMm: Double?) = operate("Aplicando parâmetros…","Parâmetros salvos.") { s ->
        require(tolerance in 1..255) { "Informe tolerância entre 1 e 255." }
        require(heightMm == null || (heightMm.isFinite() && heightMm in 0.001..1_000_000.0)) { "Use uma altura entre 0,001 e 1.000.000 mm." }
        if (s.tolerance == tolerance && s.heightMm == heightMm) s else
            s.copy(tolerance = tolerance,heightMm = heightMm,model = null,triangles = 0,
                approved = if (s.tolerance != tolerance) emptySet() else s.approved)
    }
    fun generate() {
        if (mutable.value?.busy != false) return
        cancelFlag.set(false)
        operate("Gerando no aparelho…","Modelo pronto para inspecionar e exportar.") { s ->
            require(s.approved.size == 8) { "Confirme as oito vistas antes de gerar o modelo." }
            fun cancelled() { if (cancelFlag.get()) throw CancellationException("Geração cancelada. As vistas continuam salvas.") }
            val views = (0..7).map { i ->
                cancelled()
                val bmp = image(s,i)
                try { VistaImagem.vista(bmp,i*45) } finally { bmp.recycle() }
            }
            val mesh = MotorVisual.reconstruir(views,40,s.tolerance,s.heightMm,::cancelled)
            val key = UUID.randomUUID().toString()
            val dir = File(models,key)
            check(dir.mkdir()) { "Não foi possível criar a pasta do modelo." }
            try {
                fun write(ext: String, writer: (OutputStream) -> Unit) {
                    cancelled()
                    File(dir,"objeto360.$ext").outputStream().buffered().use(writer)
                }
                write("obj") { MotorVisual.escreverObj(mesh,it) }
                write("stl") { MotorVisual.escreverStl(mesh,it) }
                write("glb") { MotorVisual.escreverGlb(mesh,it) }
                cancelled()
            } catch (e: Exception) { dir.deleteRecursively(); throw e }
            s.copy(model = key,triangles = mesh.faces.size)
        }
    }
    fun cancel() { cancelFlag.set(true) }
    fun modelFile(s: ScanSession, ext: String): File {
        require(ext in setOf("obj","stl","glb"))
        val dir = File(models,UUID.fromString(requireNotNull(s.model)).toString())
        return File(dir,"objeto360.$ext")
    }
    fun export(modelId: String, ext: String, uri: Uri) = operate("Gravando no destino escolhido…","Arquivo exportado.") { s ->
        val file = modelFile(s.copy(model = modelId),ext)
        val out = app.contentResolver.openOutputStream(uri,"wt") ?: throw IOException("O destino não pôde ser aberto.")
        out.use { to -> file.inputStream().use { from -> from.copyTo(to) } }
        s
    }
}
