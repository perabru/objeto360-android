package br.com.pixelacademy.objeto360

import android.Manifest
import android.content.Intent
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
import java.util.Locale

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
    private lateinit var clock: TextView
    private lateinit var position: TextView
    private lateinit var instruction: TextView
    private lateinit var subtitle: TextView
    private lateinit var progress: StepsView
    private lateinit var mainButton: Button
    private lateinit var exampleButton: Button
    private lateinit var watchButton: Button
    private lateinit var guides: View
    private var phase = FilmPhase.CLOSED
    private var elapsed = 0L
    private var message = ""
    private var completion = ""
    private var saveError = false
    private var autoOpen = true
    private var awaitingPermission = false
    private var askedPermission = false
    private var foreground = false
    private var reviewWhenReady = false
    private var importing = false
    private var lastClip: File? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        awaitingPermission = false
        if (granted) {
            autoOpen = true
            startIfRequested()
        } else {
            autoOpen = false
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SessionStore.get(this)
        autoOpen = savedInstanceState == null
        askedPermission = savedInstanceState?.getBoolean("permissao-pedida") ?: false
        awaitingPermission = savedInstanceState?.getBoolean("aguarda-permissao") ?: false
        lastClip = store.recentFilm()
        buildScreen()
        camera = FilmCamera(this, preview, ::updateStatus, ::finishFilm)
        store.state.observe(this) {
            lastClip = store.recentFilm()
            refresh()
        }
        refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("nova-filmagem", false)) {
            autoOpen = true
            startIfRequested()
        }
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
        startIfRequested()
    }

    override fun onPause() {
        foreground = false
        super.onPause()
    }

    override fun onStop() {
        reviewWhenReady = false
        camera.close()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    private fun startIfRequested() {
        if (!foreground || !autoOpen || awaitingPermission || importing ||
            phase == FilmPhase.RECORDING || phase == FilmPhase.FINALIZING || phase == FilmPhase.OPENING) return
        autoOpen = false
        if (hasCameraPermission()) {
            reviewWhenReady = true
            completion = ""
            saveError = false
            elapsed = 0
            camera.open()
        } else if (!askedPermission || shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            awaitingPermission = true
            askedPermission = true
            permission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun hasCameraPermission() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    private fun updateStatus(status: FilmStatus) {
        if (isDestroyed) return
        val sameRecording = phase == FilmPhase.RECORDING && status.phase == FilmPhase.RECORDING
        val sameDisplay = sameRecording && status.elapsedMs / 1000 == elapsed / 1000 &&
            status.message == message && CaptureTimeline.completedViews(status.elapsedMs) == CaptureTimeline.completedViews(elapsed)
        phase = status.phase
        elapsed = status.elapsedMs
        message = status.message
        if (sameDisplay) return
        if (foreground && (phase == FilmPhase.OPENING || phase == FilmPhase.RECORDING)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        refresh()
    }

    private fun finishFilm(file: File, durationMs: Long, complete: Boolean) {
        importing = true
        if (!isDestroyed) refresh()
        // The store must finish saving even if Android recreated this screen.
        store.importFilm(file, durationMs, complete) { ready ->
            if (isDestroyed || isFinishing) return@importFilm
            importing = false
            lastClip = store.recentFilm()
            saveError = lastClip?.name != file.name
            completion = when {
                saveError -> store.state.value?.message.orEmpty().ifBlank { "Confira o espaço livre e tente novamente." }
                ready -> "As oito vistas estão disponíveis na bancada."
                complete -> store.state.value?.message.orEmpty().ifBlank { "Você pode rever o vídeo ou fazer outra tomada." }
                else -> "O vídeo parcial está salvo. Uma volta completa registra as oito vistas."
            }
            val openReview = ready && complete && foreground && reviewWhenReady
            reviewWhenReady = false
            refresh()
            if (openReview) openBench()
            else startIfRequested()
        }
    }

    private fun primaryAction() {
        if (phase == FilmPhase.RECORDING) {
            camera.stop()
        } else if (!hasCameraPermission() && askedPermission && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            autoOpen = true
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } else {
            autoOpen = true
            startIfRequested()
        }
    }

    private fun openBench(example: Boolean = false) {
        autoOpen = false
        reviewWhenReady = false
        camera.close()
        if (example) store.example()
        startActivity(Intent(this, MainActivity::class.java))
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
        header.addView(action("Bancada", false) { openBench() })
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
        clock = hud().apply { setTextColor(textColor) }
        pane.addView(badge, FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply {
            marginStart = dp(12); topMargin = dp(10)
        })
        pane.addView(clock, FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply {
            marginEnd = dp(12); topMargin = dp(10)
        })
        return pane
    }

    private fun controls(): LinearLayout {
        val block = column().apply { setPadding(dp(18), dp(14), dp(18), dp(8)) }
        val strip = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        position = label(12, blue, true).apply { letterSpacing = .08f }
        progress = StepsView()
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
        val recording = phase == FilmPhase.RECORDING && !importing
        val waiting = phase == FilmPhase.OPENING || phase == FilmPhase.FINALIZING || importing
        val denied = !hasCameraPermission()
        val index = CaptureTimeline.angleAt(elapsed).coerceIn(0, 7)
        val done = CaptureTimeline.completedViews(elapsed)
        val seconds = elapsed / 1000
        clock.text = String.format(Locale.ROOT, "%02d:%02d / %02d:%02d", seconds / 60, seconds % 60,
            CaptureTimeline.END_MS / 60000, (CaptureTimeline.END_MS / 1000) % 60)
        clock.visibility = if (recording) View.VISIBLE else View.GONE
        guides.visibility = if (recording || phase == FilmPhase.OPENING) View.VISIBLE else View.INVISIBLE
        val stateName: String
        val heading: String
        val detail: String
        val actionName: String
        when {
            importing || phase == FilmPhase.FINALIZING -> {
                stateName = "SALVANDO"
                heading = if (importing) "Preparando sua filmagem" else "Encerrando a tomada"
                detail = "O vídeo será guardado neste aparelho."
                actionName = "Aguarde…"
            }
            recording -> {
                stateName = "●  GRAVANDO"
                heading = CaptureTimeline.instruction(elapsed)
                detail = "Mantenha o celular fixo e gire só a base, no sentido anti-horário."
                actionName = "Parar e salvar"
            }
            phase == FilmPhase.OPENING -> {
                stateName = "ABRINDO"
                heading = "Enquadre a peça"
                detail = "Centralize a peça dentro das marcas do visor."
                actionName = "Abrindo câmera…"
            }
            denied -> {
                stateName = "SEM CÂMERA"
                heading = "Ative a câmera"
                detail = "Permita o acesso à câmera para iniciar a filmagem. Você também pode experimentar uma peça de exemplo."
                actionName = if (askedPermission && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) "Permitir nas configurações" else "Permitir câmera"
            }
            saveError -> {
                stateName = "FALHA AO SALVAR"
                heading = "Confira a filmagem"
                detail = completion
                actionName = "Tentar novamente"
            }
            phase == FilmPhase.ERROR -> {
                stateName = "CÂMERA INDISPONÍVEL"
                heading = "A câmera não iniciou"
                detail = message.ifBlank { "Verifique a câmera ou experimente a peça de exemplo." }
                actionName = "Tentar novamente"
            }
            else -> {
                stateName = if (lastClip == null) "EM ESPERA" else "VÍDEO SALVO"
                heading = if (lastClip == null) "Enquadre a peça" else "Filmagem salva"
                detail = completion.ifBlank { if (lastClip == null) "Apoie o celular e centralize a peça em uma base giratória." else "Reveja a última filmagem ou inicie outra volta." }
                actionName = if (lastClip == null) "Iniciar filmagem" else "Nova filmagem"
            }
        }
        badge.text = stateName
        badge.setTextColor(if (recording) yellow else neon)
        position.text = if (recording) "VISTA ${index + 1} DE 8   ·   ${index * 45}°" else "CAPTURA 360°"
        progress.steps = if (recording) done else 0
        progress.visibility = if (recording) View.VISIBLE else View.INVISIBLE
        if (instruction.text.toString() != heading) instruction.text = heading
        subtitle.text = detail
        mainButton.text = actionName
        mainButton.isEnabled = !waiting
        mainButton.alpha = if (waiting) .58f else 1f
        if (mainButton.tag != recording) {
            mainButton.tag = recording
            mainButton.background = buttonBackground(true, recording)
        }
        exampleButton.visibility = if (!recording && !waiting) View.VISIBLE else View.GONE
        watchButton.visibility = if (lastClip != null && !recording && !waiting) View.VISIBLE else View.GONE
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

    private inner class StepsView : View(this@FilmActivity) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        var steps = 0
            set(value) { if (field != value) { field = value; invalidate() } }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: Canvas) {
            val gap = dp(3).toFloat()
            val w = (width - gap*7) / 8f
            for (i in 0..7) {
                pen.color = if (i < steps) blue else if (i == steps) yellow else stroke
                val x = i * (w + gap)
                canvas.drawRoundRect(x, height/2f-dp(2), x+w, height/2f+dp(2), dp(2).toFloat(), dp(2).toFloat(), pen)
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
