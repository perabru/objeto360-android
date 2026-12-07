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
import br.com.pixelacademy.objeto360.motor.Malha
import br.com.pixelacademy.objeto360.motor.MotorVisual
import br.com.pixelacademy.objeto360.motor.Vista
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
    val triangles: Int = 0,
    val film: String? = null,
    val viewAngles: List<Double>? = null
) {
    val automatic: Boolean get() = viewAngles != null
}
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
    private val films = File(app.filesDir, "filmagens")
    private val pendingFilms = ArrayDeque<() -> Unit>()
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
            .put("filmagem",s.film ?: JSONObject.NULL)
        s.viewAngles?.let { json.put("posicoes", JSONArray(it)) }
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
        val angles = j.optJSONArray("posicoes")?.let { list -> List(list.length()) { list.getDouble(it) } }
        val count = angles?.size ?: 8
        require(count > 0 && p.length() == count)
        return ScanSession(id,j.getBoolean("exemplo"),j.getLong("criada"),
            List(count) { if (p.isNull(it)) null else p.getString(it) }, (0 until a.length()).map { a.getInt(it) }.toSet(),
            j.getInt("indice"), j.getInt("tolerancia"), if (j.isNull("altura")) null else j.getDouble("altura"),
            if (j.isNull("modelo")) null else j.getString("modelo"),j.getInt("triangulos"),
            if (j.isNull("filmagem")) null else j.getString("filmagem"), angles)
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
                main.post { finish(ScanState(after, message = success)) }
            } catch (e: Exception) {
                main.post { finish(before.copy(busy = false, message = e.localizedMessage ?: "Falha ao concluir a operação.")) }
            }
        }
    }
    private fun finish(result: ScanState) {
        mutable.value = result
        if (mutable.value?.busy == false) pendingFilms.removeFirstOrNull()?.invoke()
    }

    private fun storedFilm(name: String?): File? {
        if (name == null || File(name).name != name || !name.endsWith(".mp4", ignoreCase = true)) return null
        return File(films, name).takeIf { it.isFile && it.length() > 0 }
    }

    fun recentFilm(): File? = storedFilm(prefs.getString("ultima-filmagem", null))
    fun filmHistory(): List<File> {
        val names = prefs.getStringSet("filmagens-salvas", emptySet()).orEmpty()
        return (names + listOfNotNull(prefs.getString("ultima-filmagem", null)))
            .mapNotNull(::storedFilm).sortedByDescending { it.lastModified() }
    }
    fun filmFile(session: ScanSession): File? = storedFilm(session.film)

    private fun registerFilm(file: File): String {
        require(file.parentFile?.canonicalFile == films.canonicalFile && storedFilm(file.name) != null) {
            "O arquivo de vídeo não está disponível."
        }
        val saved = prefs.getStringSet("filmagens-salvas", emptySet()).orEmpty() + file.name
        prefs.edit().putStringSet("filmagens-salvas", saved).putString("ultima-filmagem", file.name).apply()
        return file.name
    }

    /** A captura automática conserva a filmagem e as vistas mesmo quando a cobertura é insuficiente. */
    fun finishAutoScan(views: List<Vista>, mesh: Malha?, film: File?, detail: String = "", onReady: (Boolean) -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { finishAutoScan(views, mesh, film, detail, onReady) }
            return
        }
        val before = requireNotNull(mutable.value)
        if (before.busy) {
            pendingFilms.addLast { finishAutoScan(views, mesh, film, detail, onReady) }
            return
        }
        mutable.value = before.copy(busy = true, message = "Salvando o escaneamento…")
        work.execute {
            val video = film?.let {
                runCatching { FilmFrames(it).use { _ -> registerFilm(it) } }.getOrNull()
            }
            var modelError: String? = null
            val result = runCatching {
                if (views.isEmpty()) null else saveAutoSession(views, mesh, video) { modelError = it }
            }
            val session = result.getOrNull()
            val ready = session?.model != null
            val message = buildList {
                when {
                    result.isFailure -> add(result.exceptionOrNull()?.localizedMessage ?: "Falha ao salvar o escaneamento.")
                    ready -> add("Modelo 3D salvo.")
                    else -> {
                        if (session != null) add("Escaneamento parcial salvo.")
                        add(modelError ?: detail.ifBlank { "Faltaram vistas distintas da peça para formar o modelo." })
                    }
                }
                if (!ready && video != null) add("Filmagem disponível na bancada.")
                if (film != null && video == null) add("O vídeo não pôde ser aberto.")
            }.joinToString(" ")
            main.post {
                finish(ScanState(session ?: before.session, message = message))
                onReady(ready)
            }
        }
    }

    private fun saveAutoSession(views: List<Vista>, mesh: Malha?, video: String?, onModelFailure: (String) -> Unit): ScanSession {
        val session = ScanSession(film = video, viewAngles = views.map { it.anguloGraus })
        var key: String? = null
        try {
            val photos = views.mapIndexed { i, view ->
                val bitmap = VistaImagem.foto(view)
                try { storePhoto(session, i, bitmap) } finally { bitmap.recycle() }
            }
            if (mesh != null) {
                try {
                    key = writeModel(mesh)
                } catch (e: Exception) {
                    onModelFailure("Falha ao salvar o modelo. ${e.localizedMessage.orEmpty()}")
                }
            }
            val result = session.copy(photos = photos, model = key, triangles = if (key != null) requireNotNull(mesh).faces.size else 0)
            save(result)
            prefs.edit().putString("atual", result.id).apply()
            return result
        } catch (e: Exception) {
            key?.let { File(models, it).deleteRecursively() }
            folder(session.id).deleteRecursively()
            throw e
        }
    }

    /** Um clipe parcial continua disponível para reprodução; só uma volta completa abre uma sessão nova. */
    fun importFilm(file: File, durationMs: Long, complete: Boolean, onReady: (Boolean) -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { importFilm(file, durationMs, complete, onReady) }
            return
        }
        val before = requireNotNull(mutable.value)
        if (before.busy) {
            pendingFilms.addLast { importFilm(file, durationMs, complete, onReady) }
            return
        }
        val progress = if (complete) "Preparando as oito vistas do vídeo…" else "Salvando a filmagem…"
        mutable.value = before.copy(busy = true, message = progress)
        work.execute {
            var imported: ScanSession? = null
            var message: String
            try {
                require(file.parentFile?.canonicalFile == films.canonicalFile && storedFilm(file.name) != null) {
                    "O arquivo de vídeo não está disponível."
                }
                FilmFrames(file).use { frames ->
                    registerFilm(file)
                    // O contador do Recorder pode terminar antes do último quadro exibido pelo MP4.
                    if (complete) {
                        frames.scanTimes()?.let { times ->
                            imported = makeFilmSession(before.session, file, frames, times)
                        }
                    }
                }
                val session = imported
                message = when {
                    session == null && complete -> "Filmagem salva. Faltaram quadros em uma das pausas. Ilumine a peça e repita a volta."
                    session == null -> "Filmagem parcial salva. Faça uma volta completa para obter as oito vistas."
                    session.approved.size == 8 -> "Oito vistas extraídas e validadas. Confira os ângulos antes de gerar o modelo."
                    session.approved.isEmpty() -> "Verifique o fundo, o contraste e se a peça girou. Confira as oito vistas."
                    else -> "Oito vistas extraídas. Revise as silhuetas de " +
                        (0..7).filter { it !in session.approved }.joinToString { "${it * 45}°" } + "."
                }
            } catch (e: Exception) {
                message = e.localizedMessage ?: "Falha ao ler a filmagem."
            }
            val session = imported
            main.post {
                finish(ScanState(session ?: before.session, message = message))
                onReady(session != null)
            }
        }
    }

    private fun makeFilmSession(prior: ScanSession, file: File, frames: FilmFrames, times: List<Long>): ScanSession {
        val session = ScanSession(tolerance = prior.tolerance, film = file.name)
        // A escala física pertence à peça anterior; a nova tomada começa em unidades relativas.
        val approved = mutableSetOf<Int>()
        val signatures = mutableListOf<IntArray>()
        try {
            val photos = times.mapIndexed { index, time ->
                val photo = frames.squareAt(time)
                try {
                    val view = VistaImagem.vista(photo, index * 45)
                    signatures.add(FilmFrameChecks.signature(view))
                    try {
                        MotorVisual.segmentar(view, session.tolerance)
                        approved.add(index)
                    } catch (_: IllegalArgumentException) {
                        // Manter este quadro permite ajustar a tolerância ou refazer o ângulo na bancada.
                    }
                    storePhoto(session, index, photo)
                } finally { photo.recycle() }
            }
            // Uma peça simétrica também pode aparentar imobilidade. O aluno pode confirmar as vistas.
            if (FilmFrameChecks.appearsStatic(signatures)) approved.clear()
            val result = session.copy(photos = photos, approved = approved, index = (0..7).firstOrNull { it !in approved } ?: 0)
            save(result)
            prefs.edit().putString("atual", result.id).apply()
            return result
        } catch (e: Exception) {
            folder(session.id).deleteRecursively()
            throw e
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
        val file = File(dir, "vista-${index}-${UUID.randomUUID()}.png")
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
    fun capturedImage(s: ScanSession, index: Int): Bitmap = image(s,index)

    fun inspect(s: ScanSession): Inspection? {
        if (s.photos[s.index] == null) return null
        val bmp = image(s,s.index)
        return try {
            val mask = MotorVisual.segmentar(VistaImagem.vista(bmp,s.index*45),s.tolerance)
            val percent = 100 * mask.pixels.count { it } / mask.pixels.size
            Inspection(bmp,VistaImagem.silhueta(mask),"Objeto ocupa $percent% da imagem. A silhueta roxa deve acompanhar todo o contorno.")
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
            s.copy(model = writeModel(mesh,::cancelled), triangles = mesh.faces.size)
        }
    }

    private fun writeModel(mesh: Malha, checkCancelled: () -> Unit = {}): String {
        require(mesh.vertices.isNotEmpty() && mesh.faces.isNotEmpty()) { "O modelo não contém uma superfície." }
        val key = UUID.randomUUID().toString()
        val dir = File(models,key)
        check(dir.mkdir()) { "Não foi possível criar a pasta do modelo." }
        try {
            fun write(ext: String, writer: (OutputStream) -> Unit) {
                checkCancelled()
                File(dir,"objeto360.$ext").outputStream().buffered().use(writer)
            }
            write("obj") { MotorVisual.escreverObj(mesh,it) }
            write("stl") { MotorVisual.escreverStl(mesh,it) }
            write("glb") { MotorVisual.escreverGlb(mesh,it) }
            checkCancelled()
        } catch (e: Exception) { dir.deleteRecursively(); throw e }
        return key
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
