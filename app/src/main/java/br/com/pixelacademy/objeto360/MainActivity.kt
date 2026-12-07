package br.com.pixelacademy.objeto360

import android.Manifest
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val ink = 0xfff4efff.toInt()
    private val faded = 0xffbdb8d9.toInt()
    private val violet = 0xffbc7aff.toInt()
    private val pale = 0xff343150.toInt()
    private val paper = 0xff100e20.toInt()
    private val white = 0xffffffff.toInt()
    private val panel = 0xff201c34.toInt()
    private val blue = 0xff8abaff.toInt()
    private val yellow = 0xffffe178.toInt()
    private val pool = Executors.newSingleThreadExecutor()
    private lateinit var store: SessionStore
    private lateinit var capture: CaptureController
    private lateinit var screen: LinearLayout
    private lateinit var sessionTitle: TextView
    private lateinit var details: TextView
    private lateinit var feedback: TextView
    private lateinit var cameraHint: TextView
    private lateinit var cameraFrame: FrameLayout
    private lateinit var openCamera: Button
    private lateinit var photograph: Button
    private lateinit var approve: Button
    private lateinit var generate: Button
    private lateinit var cancel: Button
    private lateinit var inspectModel: Button
    private lateinit var sendModel: Button
    private lateinit var exportModel: Button
    private lateinit var photo: ImageView
    private lateinit var mask: ImageView
    private lateinit var reviewHint: TextView
    private lateinit var resultHint: TextView
    private lateinit var photoPair: LinearLayout
    private lateinit var sessionButtons: LinearLayout
    private lateinit var settingsBtn: Button
    private lateinit var filmBtn: Button
    private lateinit var manualCard: LinearLayout
    private lateinit var framesButton: Button
    private var openModelOnArrival = false
    private var loadingModel = false
    private lateinit var angleTitle: TextView
    private lateinit var cameraControls: LinearLayout
    private val angles = mutableListOf<Button>()
    private var inspectKey = ""
    private var inspection: Inspection? = null
    private var visual: MeshView? = null
    private var visualDialog: AlertDialog? = null
    private var exportId: String? = null
    private var exportExt: String? = null
    private var renderGeneration = 0
    private val availableFormats = listOf("obj","stl","glb")
    private val formatLabels = arrayOf("OBJ · malha de referências e faces", "STL · superfície triangular", "GLB · modelo para visualizadores glTF")
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) capture.open() else store.info("A captura precisa da câmera. Você pode começar pelo exemplo sintético ou conceder a permissão nas configurações do app.")
    }
    private val destination = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val id = exportId
        val ext = exportExt
        exportId = null; exportExt = null
        if (result.resultCode == RESULT_OK && uri != null && id != null && ext != null) store.export(id,ext,uri)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SessionStore.get(this)
        openModelOnArrival = savedInstanceState?.getBoolean("ver-modelo") ?: intent.getBooleanExtra("abrir-modelo",false)
        exportId = savedInstanceState?.getString("destino-modelo")
        exportExt = savedInstanceState?.getString("destino-formato")
        WindowCompat.setDecorFitsSystemWindows(window,false)
        val scroll = ScrollView(this).apply { setBackgroundColor(paper); isFillViewport = true }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, wi ->
            val bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            wi
        }
        screen = column().apply { setPadding(dp(14),dp(20),dp(14),dp(18)) }
        scroll.addView(screen)
        setContentView(scroll)
        screen.addView(label("OBJETO360",12,blue,true))
        screen.addView(label("Bancada",34,ink,true))
        val home = card("Sessão")
        sessionTitle = label("",18,ink,true).also { home.addView(it) }
        details = label("",14,faded).also { home.addView(it) }
        sessionButtons = column().also { home.addView(it) }
        sessionButtons.addView(button("Abrir escâner",true) {
            closeCamera()
            startActivity(Intent(this, FilmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("nova-filmagem", true))
            finish()
        })
        sessionButtons.addView(button("Experimentar exemplo") { closeCamera(); store.example() })
        row(sessionButtons,button("Fotos manuais") { closeCamera(); store.start() },button("Retomar sessão") { history() })
        sessionButtons.addView(button("Filmagens salvas") {
            val clips = store.filmHistory()
            if (clips.isEmpty()) {
                store.info("Sua primeira filmagem aparecerá aqui depois da gravação.")
            } else {
                val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM)
                val labels = clips.map { format.format(Date(it.lastModified())) }.toTypedArray()
                AlertDialog.Builder(this).setTitle("Filmagens salvas").setItems(labels) { _, i ->
                    FilmPlaybackActivity.open(this, clips[i])
                }.setNegativeButton("Voltar", null).show()
            }
        })
        filmBtn = button("Ver filmagem desta sessão") {
            val file = store.state.value?.session?.let(store::filmFile) ?: return@button
            FilmPlaybackActivity.open(this, file)
        }.also { home.addView(it) }
        framesButton = button("Ver imagens do escaneamento") { capturedImages() }.also { home.addView(it) }
        feedback = label("",15,yellow,true).also {
            it.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            home.addView(it)
        }
        val captureCard = card("Oito vistas").also { manualCard = it }
        captureCard.addView(label("Selecione um ângulo para conferir o contorno. Se precisar refazer uma vista, mantenha o celular fixo e gire a peça até a marca indicada.",15,faded))
        for (r in 0..1) {
            val strip = LinearLayout(this)
            for (c in 0..3) {
                val i = 4*r+c
                val b = button("${45*i}°") { store.select(i) }.apply { textSize = 13f; setPadding(0,0,0,0) }
                angles.add(b); strip.addView(b,weighted())
            }
            captureCard.addView(strip)
        }
        angleTitle = label("",20,ink,true).also { captureCard.addView(it) }
        cameraFrame = object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int,heightMeasureSpec: Int) {
                val side = minOf(View.MeasureSpec.getSize(widthMeasureSpec),dp(340))
                val exact = View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY)
                super.onMeasure(exact,exact)
            }
        }
        val preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            contentDescription = "Prévia da câmera traseira"
        }
        cameraFrame.addView(preview)
        cameraFrame.addView(object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                for (color in listOf(0x88111717.toInt(),white)) {
                    paint.color = color
                    paint.strokeWidth = if (color == white) dp(1).toFloat() else dp(3).toFloat()
                    canvas.drawLine(w/2,h*.06f,w/2,h*.94f,paint)
                    canvas.drawLine(w*.44f,h/2,w*.56f,h/2,paint)
                }
            }
        })
        captureCard.addView(cameraFrame,LinearLayout.LayoutParams(-1,-2).apply { gravity=Gravity.CENTER_HORIZONTAL })
        cameraHint = label("",14,faded).also { captureCard.addView(it) }
        cameraControls = LinearLayout(this).also { captureCard.addView(it) }
        openCamera = button("Abrir câmera") {
            if (capture.stage == CaptureStage.READY) closeCamera()
            else if (ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) capture.open()
            else permission.launch(Manifest.permission.CAMERA)
        }
        photograph = button("Fotografar",true) { capture.take(store::receive) }
        cameraControls.addView(openCamera,weighted()); cameraControls.addView(photograph,weighted())
        capture = CaptureController(this,preview) { _,message ->
            cameraHint.text = message
            store.state.value?.let(::renderControls)
        }
        photoPair = LinearLayout(this).also { captureCard.addView(it) }
        photo = imageBox(photoPair,"Foto")
        mask = imageBox(photoPair,"Silhueta")
        reviewHint = label("",14,faded).also { captureCard.addView(it) }
        approve = button("Confirmar vista",true) { store.confirm() }.also { captureCard.addView(it) }
        val model = card("Modelo local")
        resultHint = label("",15,faded).also { model.addView(it) }
        settingsBtn = button("Ajustar silhueta e escala") { settings() }.also { model.addView(it) }
        generate = button("Gerar modelo",true) { closeCamera(); store.generate() }.also { model.addView(it) }
        cancel = button("Cancelar geração") { store.cancel() }.also { model.addView(it) }
        inspectModel = button("Inspecionar em 3D",true) { viewModel() }.also { model.addView(it) }
        exportModel = button("Exportar arquivo") { formats(false) }
        sendModel = button("Compartilhar") { formats(true) }
        row(model,exportModel,sendModel)
        store.state.observe(this,::render)
    }

    private fun render(state: ScanState) {
        val s = state.session
        sessionTitle.text = when {
            s.automatic -> "Escaneamento automático"
            s.synthetic -> "Exemplo sintético"
            else -> "Captura da bancada"
        }
        details.text = if (s.automatic) {
            if (s.photos.size == 1) "1 imagem capturada" else "${s.photos.size} imagens capturadas"
        } else "${s.photos.count { it != null }}/8 fotos · ${s.approved.size}/8 vistas confirmadas"
        feedback.text = state.message
        feedback.visibility = if (state.message.isEmpty()) View.GONE else View.VISIBLE
        manualCard.visibility = if (s.automatic) View.GONE else View.VISIBLE
        framesButton.visibility = if (s.automatic) View.VISIBLE else View.GONE
        if (s.automatic) {
            if (inspectKey.isNotEmpty()) {
                inspectKey = ""
                renderGeneration++
                inspection = null
                photo.setImageDrawable(null)
                mask.setImageDrawable(null)
            }
            resultHint.text = if (s.model == null) "Captura parcial. Abra o escâner para fazer uma nova passagem ao redor da peça."
                else "${s.triangles} triângulos · Escala relativa"
            renderControls(state)
            if (openModelOnArrival && !state.busy && s.model != null) {
                openModelOnArrival = false
                viewModel()
            }
            return
        }
        val key = "${s.id}|${s.index}|${s.photos[s.index]}|${s.tolerance}"
        if (key != inspectKey) {
            inspectKey = key
            val generation = ++renderGeneration
            inspection = null
            photo.setImageDrawable(null); mask.setImageDrawable(null)
            if (s.photos[s.index] != null) pool.execute {
                val result = runCatching { store.inspect(s) }
                runOnUiThread {
                    if (generation == renderGeneration && !isDestroyed) {
                        inspection = result.getOrNull()
                        photo.setImageBitmap(inspection?.photo); mask.setImageBitmap(inspection?.mask)
                        reviewHint.text = inspection?.detail ?: result.exceptionOrNull()?.localizedMessage
                        store.state.value?.let(::renderControls)
                    }
                }
            }
        }
        angleTitle.text = "Vista de ${s.index*45}°"
        photo.contentDescription = "Foto ${if (s.synthetic) "sintética" else "capturada"} a ${s.index*45} graus"
        mask.contentDescription = "Máscara da vista a ${s.index*45} graus"
        angles.forEachIndexed { i, b ->
            val approved = i in s.approved
            b.text = "${i*45}°${if (approved) " ✓" else ""}"
            b.contentDescription = "Vista de ${i*45} graus, ${if (approved) "confirmada" else if (s.photos[i] != null) "aguarda revisão" else "vazia"}"
            b.isSelected = i == s.index
            styleButton(b, i == s.index)
        }
        reviewHint.text = inspection?.detail ?: if (s.photos[s.index] == null)
            "Ainda sem foto neste ângulo. Use fundo uniforme e contrastante e deixe margem ao redor da peça." else "Abrindo a foto e sua silhueta…"
        resultHint.text = buildString {
            append("Resolução de 40 células por eixo. Tolerância de cor ${s.tolerance}. ")
            append(s.heightMm?.let { "Altura de referência: $it mm." } ?: "Escala relativa. Para calibrar, informe a altura real da peça.")
            if (s.model != null) append(" Modelo com ${s.triangles} triângulos.")
        }
        if (s.synthetic) cameraHint.text = "Estas vistas vêm de uma peça sintética gerada no aparelho."
        else if (capture.stage == CaptureStage.CLOSED) cameraHint.text = "Centralize o eixo e fotografe a peça inteira, sem mover o celular."
        renderControls(state)
    }
    private fun renderControls(state: ScanState) {
        val s = state.session
        val free = !state.busy && capture.stage !in setOf(CaptureStage.TAKING,CaptureStage.OPENING)
        enableTree(sessionButtons,free)
        filmBtn.visibility = if (store.filmFile(s) != null) View.VISIBLE else View.GONE
        framesButton.isEnabled = free
        inspectModel.isEnabled = free && s.model != null
        exportModel.isEnabled = free && s.model != null
        sendModel.isEnabled = free && s.model != null
        settingsBtn.visibility = if (s.automatic) View.GONE else View.VISIBLE
        generate.visibility = if (s.automatic) View.GONE else View.VISIBLE
        cancel.visibility = if (state.busy && state.message.startsWith("Gerando no aparelho")) View.VISIBLE else View.GONE
        if (s.automatic) return
        angles.forEach { it.isEnabled = free }
        cameraFrame.visibility = if (!s.synthetic && capture.stage != CaptureStage.CLOSED) View.VISIBLE else View.GONE
        cameraControls.visibility = if (s.synthetic) View.GONE else View.VISIBLE
        openCamera.text = if (capture.stage == CaptureStage.READY) "Fechar câmera" else "Abrir câmera"
        openCamera.isEnabled = free
        photograph.text = if (s.photos[s.index] == null) "Fotografar" else "Refazer foto"
        photograph.isEnabled = free && capture.stage == CaptureStage.READY
        photoPair.visibility = if (s.photos[s.index] != null) View.VISIBLE else View.GONE
        approve.text = if (s.index in s.approved) "Vista confirmada ✓" else "Confirmar vista"
        approve.isEnabled = free && inspection?.mask != null && s.index !in s.approved
        generate.isEnabled = free && s.approved.size == 8
        settingsBtn.isEnabled = free
    }
    private fun closeCamera() { if (capture.stage != CaptureStage.CLOSED) capture.close() }
    private fun history() {
        val sessions = store.history()
        val names = sessions.map { s ->
            val title = when {
                s.automatic && s.model != null -> "Modelo automático"
                s.automatic -> "Escaneamento parcial"
                s.synthetic -> "Exemplo sintético"
                else -> "Captura"
            }
            val count = if (s.automatic) "${s.photos.size} img." else "${s.approved.size}/8"
            "$title · ${DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(s.created))} · $count"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Retomar sessão").setItems(names) { _,i -> closeCamera(); store.resume(sessions[i].id) }
            .setNegativeButton("Voltar",null).show()
    }
    private fun capturedImages() {
        val session = store.state.value?.session?.takeIf { it.automatic } ?: return
        val box = column().apply { setPadding(dp(12),0,dp(12),0) }
        val status = label("",15,faded)
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        box.addView(image,LinearLayout.LayoutParams(-1,minOf(dp(270),resources.displayMetrics.heightPixels / 3)))
        box.addView(status)
        var index = 0
        val previous = button("Anterior") { }
        val next = button("Próxima") { }
        var dismissed = false
        fun load(i: Int) {
            index = i
            val name = "Imagem ${i+1} de ${session.photos.size}"
            status.text = name
            image.contentDescription = name
            image.setImageDrawable(null)
            previous.isEnabled = i > 0
            next.isEnabled = i < session.photos.lastIndex
            pool.execute {
                val result = runCatching { store.capturedImage(session,i) }
                runOnUiThread {
                    if (isDestroyed || dismissed || index != i) {
                        result.getOrNull()?.recycle()
                    } else result.onSuccess { image.setImageBitmap(it) }.onFailure { status.text = "Imagem indisponível." }
                }
            }
        }
        previous.setOnClickListener { load(index-1) }
        next.setOnClickListener { load(index+1) }
        row(box,previous,next)
        val dialog = AlertDialog.Builder(this).setTitle("Imagens do escaneamento").setView(box)
            .setPositiveButton("Fechar",null).create()
        dialog.setOnDismissListener { dismissed = true }
        dialog.show()
        load(0)
    }

    private fun settings() {
        val s = store.state.value?.session ?: return
        val box = column().apply { setPadding(dp(20),dp(12),dp(20),0) }
        box.addView(label("A tolerância define quão diferente do fundo uma cor precisa ser. Um valor maior pode retirar sombras e também partes da peça. Alterá-lo pede nova conferência das oito vistas.",15,faded))
        val tol = field(box,"Tolerância de cor (1 a 255)",s.tolerance.toString(),InputType.TYPE_CLASS_NUMBER)
        box.addView(label("Meça da base ao topo da peça. O campo vazio mantém a escala relativa.",15,faded))
        val height = field(box,"Altura real em mm (opcional)",s.heightMm?.toString().orEmpty(),InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        val dialog = AlertDialog.Builder(this).setTitle("Silhueta e escala").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Salvar",null).setNegativeButton("Voltar",null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val t = tol.text.toString().toIntOrNull()
                val raw = height.text.toString().trim().replace(',','.')
                val h = raw.toDoubleOrNull()
                if (t == null || t !in 1..255) tol.error = "Use um inteiro entre 1 e 255."
                else if (raw.isNotEmpty() && (h == null || !h.isFinite() || h !in 0.001..1_000_000.0)) height.error = "Informe de 0,001 a 1.000.000 mm."
                else { dialog.dismiss(); store.settings(t,h) }
            }
        }
        dialog.show()
    }
    private fun viewModel() {
        val s = store.state.value?.session ?: return
        if (s.model == null || loadingModel || visualDialog?.isShowing == true) return
        loadingModel = true
        val file = store.modelFile(s,"obj")
        inspectModel.isEnabled = false
        pool.execute {
            val result = runCatching { file.bufferedReader().use { ObjGeometry.read(it) } }
            runOnUiThread {
                loadingModel = false
                if (isDestroyed || isFinishing || store.state.value?.session?.model != s.model) return@runOnUiThread
                store.state.value?.let(::renderControls)
                result.onSuccess { mesh ->
                    closeCamera()
                    val viewer = MeshView(this,mesh)
                    visual = viewer
                    val box = column()
                    box.addView(viewer,LinearLayout.LayoutParams(-1,minOf(dp(360),(resources.displayMetrics.heightPixels * .47).toInt())))
                    box.addView(label("Arraste para girar. Aproxime com dois dedos. ${mesh.triangles} triângulos.",15,faded))
                    row(box,button("Girar à esquerda") { viewer.girar(-45f) },button("Girar à direita") { viewer.girar(45f) })
                    row(box,button("Afastar") { viewer.aproximar(.8f) },button("Aproximar") { viewer.aproximar(1.25f) })
                    if (s.automatic) row(box,button("Exportar") { formats(false) },button("Compartilhar") { formats(true) })
                    val body = ScrollView(this).apply { addView(box) }
                    val d = AlertDialog.Builder(this).setTitle("Modelo em 3D").setView(body).setPositiveButton("Fechar",null).create()
                    d.setOnDismissListener { viewer.onPause(); visual = null; visualDialog = null }
                    visualDialog = d; d.show(); viewer.onResume()
                }.onFailure { store.info("Prévia indisponível. ${it.localizedMessage}") }
            }
        }
    }
    private fun formats(share: Boolean) {
        val s = store.state.value?.session ?: return
        val id = s.model ?: return
        AlertDialog.Builder(this).setTitle(if (share) "Compartilhar modelo" else "Exportar modelo")
            .setItems(formatLabels) { _,i ->
                val ext = availableFormats[i]
                val mime = when (ext) { "glb" -> "model/gltf-binary"; "stl" -> "model/stl"; else -> "model/obj" }
                try {
                    if (share) {
                        val uri = FileProvider.getUriForFile(this,"$packageName.files",store.modelFile(s,ext))
                        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        send.clipData = ClipData.newRawUri("Modelo Objeto360",uri)
                        startActivity(Intent.createChooser(send,"Compartilhar modelo"))
                    } else {
                        exportId = id; exportExt = ext
                        destination.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType(mime).putExtra(Intent.EXTRA_TITLE,"objeto360.$ext"))
                    }
                } catch (e: Exception) { store.info("Destino indisponível. ${e.localizedMessage}") }
            }.setNegativeButton("Voltar",null).show()
    }
    private fun field(parent: LinearLayout, title: String, value: String, kind: Int): EditText {
        val id = View.generateViewId()
        parent.addView(label(title,14,ink,true).apply { labelFor = id })
        return EditText(this).also { it.id=id; it.inputType=kind; it.setText(value); parent.addView(it) }
    }
    private fun dp(v: Int) = (resources.displayMetrics.density*v+.5f).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text=value; textSize=size.toFloat(); setTextColor(color); includeFontPadding=true
        if (bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
        setPadding(0,dp(2),0,dp(5))
    }
    private fun card(title: String): LinearLayout {
        val c = column().apply {
            setPadding(dp(15),dp(13),dp(15),dp(13))
            background = GradientDrawable().apply { setColor(panel); cornerRadius=dp(14).toFloat(); setStroke(dp(1),pale) }
        }
        screen.addView(c,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(14) })
        c.addView(label(title,23,ink,true).apply { ViewCompat.setAccessibilityHeading(this,true) })
        return c
    }
    private fun styleButton(b: Button, primary: Boolean) {
        val bg = if (primary) violet else pale
        b.backgroundTintList = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),intArrayOf(0xff302b40.toInt(),bg))
        b.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),intArrayOf(0xffa9a0b8.toInt(),if (primary) paper else ink)))
    }
    private fun button(name: String,primary: Boolean = false,onTap: () -> Unit) = Button(this).apply {
        text=name; isAllCaps=false; textSize=15f; minHeight=dp(48); minWidth=0; minimumWidth=0
        setPadding(dp(5),dp(3),dp(5),dp(3)); styleButton(this,primary); setOnClickListener { onTap() }
    }
    private fun weighted() = LinearLayout.LayoutParams(0,-2,1f)
    private fun row(parent: LinearLayout,vararg buttons: Button) {
        val strip = LinearLayout(this); buttons.forEach { strip.addView(it,weighted()) }; parent.addView(strip)
    }
    private fun imageBox(parent: LinearLayout, name: String): ImageView {
        val frame = column().apply { setPadding(dp(2),dp(2),dp(2),0) }
        val image = ImageView(this).apply { contentDescription = name; scaleType=ImageView.ScaleType.FIT_CENTER; setBackgroundColor(paper) }
        frame.addView(image,LinearLayout.LayoutParams(-1,dp(126))); frame.addView(label(name,14,faded,true)); parent.addView(frame,weighted())
        return image
    }
    private fun enableTree(view: View,enabled: Boolean) {
        view.isEnabled = enabled
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) enableTree(view.getChildAt(i),enabled)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("ver-modelo", openModelOnArrival || loadingModel || visualDialog?.isShowing == true)
        outState.putString("destino-modelo",exportId); outState.putString("destino-formato",exportExt)
    }
    override fun onPause() { visual?.onPause(); super.onPause() }
    override fun onResume() { super.onResume(); visual?.onResume() }
    override fun onStop() { closeCamera(); super.onStop() }
    override fun onDestroy() { visualDialog?.dismiss(); pool.shutdown(); super.onDestroy() }
}
