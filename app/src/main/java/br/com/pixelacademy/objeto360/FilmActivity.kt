package br.com.pixelacademy.objeto360

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File


class FilmActivity : ComponentActivity() {
    private val night = 0xff100a1d.toInt()
    private val panel = 0xff25183b.toInt()
    private val neon = 0xffcf82ff.toInt()
    private val blue = 0xff83aeff.toInt()
    private val yellow = 0xffffe45c.toInt()
    private val textColor = 0xfffaf5ff.toInt()
    private val secondary = 0xffcbbfd8.toInt()
    private val stroke = 0xff4b365e.toInt()

    private lateinit var camera: FilmCamera
    private lateinit var store: SessionStore
    private lateinit var preview: PreviewView
    private lateinit var badge: TextView
    private lateinit var position: TextView
    private lateinit var instruction: TextView
    private lateinit var subtitle: TextView
    private lateinit var progress: CoverageView
    private lateinit var mainButton: Button
    private lateinit var exampleButton: Button
    private lateinit var watchButton: Button
    private lateinit var benchButton: Button
    private lateinit var guides: View
    private lateinit var livePanel: LinearLayout
    private lateinit var liveMesh: LiveShapeView
    private var phase = FilmPhase.CLOSED
    private var scan: AutoScanProgress? = null
    private var message = ""
    private var completion = ""
    private var importing = false
    private var foreground = false
    private var openWhenReady = false
    private var askedPermission = false
    private var awaitingPermission = false
    private var lastClip: File? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        awaitingPermission = false
        refresh()
        if (granted && foreground) camera.open()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SessionStore.get(this)
        askedPermission = savedInstanceState?.getBoolean("permissao-pedida") ?: false
        awaitingPermission = savedInstanceState?.getBoolean("aguarda-permissao") ?: false
        lastClip = store.recentFilm()
        buildScreen()
        camera = FilmCamera(this, preview, ::status, { update ->
            scan = update
            refresh()
        }, ::finishScan)
        store.state.observe(this) {
            lastClip = store.recentFilm()
            refresh()
        }
        refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (foreground && hasCameraPermission() && !importing) camera.open()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("permissao-pedida", askedPermission)
        outState.putBoolean("aguarda-permissao", awaitingPermission)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        lastClip = store.recentFilm()
        refresh()
        if (!importing && hasCameraPermission()) camera.open()
        else if (!hasCameraPermission() && !askedPermission && !awaitingPermission) askCamera()
    }

    override fun onPause() {
        foreground = false
        super.onPause()
    }

    override fun onStop() {
        openWhenReady = false
        camera.close()
        super.onStop()
    }

    override fun onDestroy() {
        camera.destroy()
        super.onDestroy()
    }

    private fun hasCameraPermission() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    private fun askCamera() {
        if (awaitingPermission) return
        awaitingPermission = true
        askedPermission = true
        permission.launch(Manifest.permission.CAMERA)
    }

    private fun status(next: FilmPhase, detail: String) {
        phase = next
        message = detail
        if (next == FilmPhase.SCANNING) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else if (next != FilmPhase.FINALIZING) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        refresh()
    }

    private fun finishScan(result: ScanResult) {
        importing = true
        if (!isDestroyed && !isFinishing) refresh()
        store.finishAutoScan(result.views, result.mesh, result.film, result.detail) { ready ->
            if (isDestroyed || isFinishing) return@finishAutoScan
            importing = false
            lastClip = store.recentFilm()
            completion = store.state.value?.message.orEmpty()
            scan = null
            val showModel = ready && openWhenReady && foreground
            openWhenReady = false
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            refresh()
            if (showModel) openBench(model = true)
            else if (foreground && hasCameraPermission()) camera.open()
        }
    }

    private fun primaryAction() {
        when {
            importing || awaitingPermission -> return
            !hasCameraPermission() -> {
                if (askedPermission && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                } else askCamera()
            }
            phase == FilmPhase.SCANNING -> camera.stop()
            phase == FilmPhase.PREVIEW -> {
                scan = null
                completion = ""
                openWhenReady = true
                camera.start()
            }
            phase == FilmPhase.CLOSED || phase == FilmPhase.ERROR -> camera.open()
        }
    }

    private fun openBench(example: Boolean = false, model: Boolean = false) {
        openWhenReady = false
        if (example) store.example()
        startActivity(Intent(this, MainActivity::class.java).putExtra("abrir-modelo", model))
    }

    private fun watchClip() {
        val clip = lastClip?.takeIf { it.isFile } ?: return
        FilmPlaybackActivity.open(this, clip)
    }

    private fun buildScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = column().apply { setBackgroundColor(night) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(4), dp(12), dp(4))
        }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.ic_objeto) }, LinearLayout.LayoutParams(dp(32),dp(32)))
        val brand = SpannableString("Objeto360").apply {
            setSpan(ForegroundColorSpan(neon), 6, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        header.addView(label(22, textColor, true).apply {
            text = brand
            setPadding(dp(9), 0, dp(6), 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        benchButton = action("Bancada", false) { openBench() }
        header.addView(benchButton)
        root.addView(header, LinearLayout.LayoutParams(-1,-2))

        val cameraPane = cameraPane()
        val controls = controls()
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (landscape) {
            val content = LinearLayout(this)
            content.addView(cameraPane, LinearLayout.LayoutParams(0, -1, 1.15f))
            val scroll = ScrollView(this).apply { isFillViewport = true; addView(controls) }
            content.addView(scroll, LinearLayout.LayoutParams(0, -1, 1f))
            root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            val content = column()
            content.addView(cameraPane, LinearLayout.LayoutParams(-1, dp(210), 1f))
            content.addView(controls)
            root.addView(ScrollView(this).apply { isFillViewport = true; addView(content) },
                LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    private fun cameraPane(): FrameLayout {
        val pane = FrameLayout(this).apply { setBackgroundColor(0xff150c24.toInt()) }
        val square = FrameLayout(this).apply { setBackgroundColor(0xff20122f.toInt()) }
        preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            contentDescription = "Visor da câmera traseira"
        }
        square.addView(preview)
        guides = FramingView()
        square.addView(guides)
        pane.addView(square, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        pane.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val side = minOf(r - l, b - t)
            if (side > 0 && square.layoutParams.width != side) {
                square.layoutParams = FrameLayout.LayoutParams(side, side, Gravity.CENTER)
            }
        }
        badge = hud().apply {
            setTextColor(yellow)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        pane.addView(badge, FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply {
            marginStart = dp(12); topMargin = dp(10)
        })
        livePanel = column().apply {
            background = solid(0xee1a1028.toInt(), 11, stroke)
            setPadding(dp(5), dp(5), dp(5), dp(4))
            visibility = View.GONE
        }
        liveMesh = LiveShapeView(this)
        livePanel.addView(liveMesh, LinearLayout.LayoutParams(-1, dp(78)))
        livePanel.addView(label(10, blue, true).apply {
            text = "MODELO AO VIVO"
            gravity = Gravity.CENTER
            letterSpacing = .06f
        })
        pane.addView(livePanel, FrameLayout.LayoutParams(dp(116), -2, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(12); bottomMargin = dp(10)
        })
        return pane
    }

    private fun controls(): LinearLayout {
        val block = column().apply { setPadding(dp(18), dp(14), dp(18), dp(8)) }
        val strip = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        position = label(12, blue, true).apply { letterSpacing = .08f }
        progress = CoverageView()
        strip.addView(position, LinearLayout.LayoutParams(0,-2,1f))
        strip.addView(progress, LinearLayout.LayoutParams(dp(92), dp(12)))
        block.addView(strip)
        instruction = label(23, textColor, true).apply {
            setPadding(0,dp(6),0,0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        block.addView(instruction)
        subtitle = label(15, secondary).apply { setPadding(0,dp(4),0,dp(10)) }
        block.addView(subtitle)
        mainButton = action("", true, ::primaryAction)
        block.addView(mainButton, LinearLayout.LayoutParams(-1,-2))
        val extras = LinearLayout(this).apply { gravity = Gravity.CENTER }
        exampleButton = action("Experimentar exemplo", false) { openBench(true) }
        watchButton = action("Ver filmagem", false, ::watchClip)
        extras.addView(exampleButton, LinearLayout.LayoutParams(0, -2, 1f))
        extras.addView(watchButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        block.addView(extras, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        return block
    }

    private fun refresh() {
        if (!::mainButton.isInitialized) return
        val scanning = phase == FilmPhase.SCANNING
        val waiting = importing || phase == FilmPhase.FINALIZING || phase == FilmPhase.OPENING || awaitingPermission
        val denied = !hasCameraPermission()
        val data = scan
        val mesh = data?.preview
        guides.visibility = if (!denied && phase != FilmPhase.ERROR) View.VISIBLE else View.INVISIBLE
        livePanel.visibility = if (mesh != null && (scanning || importing || phase == FilmPhase.FINALIZING)) View.VISIBLE else View.GONE
        liveMesh.show(mesh)
        var heading: String
        var detail: String
        var actionName: String
        var stateName: String
        when {
            importing || phase == FilmPhase.FINALIZING -> {
                stateName = "FINALIZANDO"
                heading = "Salvando o escaneamento"
                detail = if (data?.canFinish == true) "Refinando a superfície para abrir o modelo em 3D." else "Guardando os dados capturados neste aparelho."
                actionName = "Aguarde…"
            }
            scanning -> {
                stateName = "●  ESCANEANDO"
                heading = if (mesh == null) "Capturando a peça" else "Modelo em formação"
                detail = data?.hint ?: "Caminhe devagar ao redor da peça, mantendo-a no centro."
                actionName = if (data?.canFinish == true) "Concluir e ver modelo" else "Encerrar captura"
            }
            denied -> {
                stateName = "CÂMERA"
                heading = "Ative a câmera"
                detail = "O visor ajuda a enquadrar a peça antes de iniciar o escaneamento."
                actionName = if (askedPermission && !awaitingPermission && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) "Permitir nas configurações" else "Permitir câmera"
            }
            phase == FilmPhase.ERROR -> {
                stateName = "CÂMERA INDISPONÍVEL"
                heading = "A câmera não abriu"
                detail = message.ifBlank { "Confira a câmera traseira e tente novamente." }
                actionName = "Tentar novamente"
            }
            phase == FilmPhase.OPENING || phase == FilmPhase.CLOSED -> {
                stateName = "VISOR"
                heading = "Enquadre a peça"
                detail = "Centralize o objeto e deixe uma margem de fundo ao redor."
                actionName = if (phase == FilmPhase.OPENING) "Abrindo câmera…" else "Abrir câmera"
            }
            else -> {
                stateName = "PRÉVIA"
                heading = "Enquadre a peça"
                detail = message.ifBlank { completion.ifBlank {
                    "Use um fundo liso. Depois de iniciar, caminhe devagar ao redor da peça mantendo-a centralizada."
                } }
                actionName = "Iniciar escaneamento"
            }
        }
        badge.text = stateName
        badge.setTextColor(if (scanning) yellow else neon)
        position.text = if (scanning) "COBERTURA   ${data?.coverage ?: 0}%" else "ESCÂNER 3D"
        progress.percent = data?.coverage ?: 0
        progress.visibility = if (scanning) View.VISIBLE else View.GONE
        if (instruction.text.toString() != heading) instruction.text = heading
        if (subtitle.text.toString() != detail) subtitle.text = detail
        mainButton.text = actionName
        mainButton.isEnabled = !waiting
        mainButton.alpha = if (waiting) .58f else 1f
        benchButton.isEnabled = !scanning && !waiting
        benchButton.alpha = if (benchButton.isEnabled) 1f else .55f
        if (mainButton.tag != scanning) {
            mainButton.tag = scanning
            mainButton.background = buttonBackground(true, scanning)
        }
        exampleButton.visibility = if (denied || phase == FilmPhase.ERROR) View.VISIBLE else View.GONE
        watchButton.visibility = if (lastClip != null && !scanning && !waiting) View.VISIBLE else View.GONE
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        textSize = size.toFloat()
        setTextColor(color)
        setTypeface(Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL))
        includeFontPadding = false
    }
    private fun solid(fill: Int, radius: Int, border: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (border != null) setStroke(dp(1), border)
    }
    private fun hud() = label(12, textColor, true).apply {
        typeface = Typeface.MONOSPACE
        letterSpacing = .04f
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = solid(0xe51a1028.toInt(), 10, 0x99734e8a.toInt())
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun buttonBackground(primary: Boolean, recording: Boolean): RippleDrawable {
        val base = if (primary) solid(if (recording) 0xffc369ff.toInt() else neon, 14) else solid(panel, 13, stroke)
        return RippleDrawable(ColorStateList.valueOf(0x4481abff), base, null)
    }
    private fun action(name: String, primary: Boolean, listener: () -> Unit) = Button(this).apply {
        isAllCaps = false
        text = name
        setTextColor(if (primary) night else textColor)
        textSize = if (primary) 17f else 14f
        setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        includeFontPadding = false
        minHeight = dp(if (primary) 52 else 48)
        minimumWidth = dp(48)
        minWidth = dp(48)
        stateListAnimator = null
        setPadding(dp(14), dp(7), dp(14), dp(7))
        backgroundTintList = null
        background = buttonBackground(primary, false)
        setOnClickListener { listener() }
    }

    private inner class CoverageView : View(this@FilmActivity) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        var percent = 0
            set(value) { if (field != value) { field = value; invalidate() } }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: Canvas) {
            val y = height / 2f
            val r = dp(3).toFloat()
            pen.color = stroke
            canvas.drawRoundRect(0f, y-r, width.toFloat(), y+r, r, r, pen)
            if (percent > 0) {
                pen.color = blue
                canvas.drawRoundRect(0f, y-r, width * percent / 100f, y+r, r, r, pen)
            }
        }
    }

    private inner class FramingView : View(this@FilmActivity) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        private val corners = Path()
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val half = w * .37f
            val start = w/2 - half
            val end = w/2 + half
            val leg = w * .075f
            corners.reset()
            for (x in listOf(start, end)) for (y in listOf(start, end)) {
                val dx = if (x == start) leg else -leg
                val dy = if (y == start) leg else -leg
                corners.moveTo(x+dx, y); corners.lineTo(x,y); corners.lineTo(x, y+dy)
            }
            pen.color = 0xb3120a1d.toInt(); pen.strokeWidth = dp(6).toFloat()
            canvas.drawPath(corners, pen)
            pen.color = neon; pen.strokeWidth = dp(2).toFloat()
            canvas.drawPath(corners, pen)
            val c = w/2
            pen.color = 0xbbf8f4ff.toInt(); pen.strokeWidth = dp(1).toFloat()
            canvas.drawLine(c-dp(6), c, c+dp(6), c, pen)
            canvas.drawLine(c, c-dp(6), c, c+dp(6), pen)
        }
    }
}
