package br.com.pixelacademy.objeto360

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class FilmExport(app: Application) : AndroidViewModel(app) {
    val busy = MutableLiveData(false)
    val message = MutableLiveData("")
    private val worker = Executors.newSingleThreadExecutor()

    fun save(file: File, uri: Uri) {
        if (busy.value == true) return
        busy.value = true
        message.value = "Salvando vídeo…"
        worker.execute {
            val result = runCatching {
                val resolver = getApplication<Application>().contentResolver
                val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("Destino indisponível.")
                output.use { to -> file.inputStream().use { it.copyTo(to) } }
            }
            message.postValue(result.fold({ "Vídeo salvo." }, { "Falha ao salvar: ${it.localizedMessage}" }))
            busy.postValue(false)
        }
    }

    override fun onCleared() { worker.shutdown() }
}

class FilmPlaybackActivity : ComponentActivity() {
    companion object {
        fun open(context: Context, file: File) {
            context.startActivity(Intent(context, FilmPlaybackActivity::class.java).putExtra("clipe", file.name))
        }
    }

    private lateinit var video: VideoView
    private lateinit var file: File
    private lateinit var export: FilmExport
    private var position = 0
    private var playWhenReady = true
    private val destination = registerForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        if (uri != null && ::file.isInitialized) export.save(file, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = intent.getStringExtra("clipe") ?: return finish()
        val folder = File(filesDir, "filmagens")
        file = File(folder, name)
        if (file.canonicalFile.parentFile != folder.canonicalFile || !file.isFile) return finish()
        position = savedInstanceState?.getInt("tempo") ?: 0
        playWhenReady = savedInstanceState?.getBoolean("tocando") ?: true
        export = ViewModelProvider(this)[FilmExport::class.java]
        val pad = (16 * resources.displayMetrics.density).toInt()
        val surface = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xff100e20.toInt())
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(surface) { view, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(b.left + pad, b.top + pad, b.right + pad, b.bottom + pad)
            insets
        }
        surface.addView(TextView(this).apply {
            text = "Sua filmagem"; textSize = 23f; setTextColor(Color.WHITE)
        })
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        video = VideoView(this)
        frame.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        surface.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        val status = TextView(this).apply {
            setTextColor(0xffffdf69.toInt())
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        surface.addView(status)
        val controls = LinearLayout(this)
        val back = Button(this).apply { text = "Voltar"; isAllCaps = false; setOnClickListener { finish() } }
        val save = Button(this).apply {
            text = "Salvar MP4"; isAllCaps = false
            setOnClickListener { destination.launch("Objeto360-${file.lastModified()}.mp4") }
        }
        for (button in listOf(back, save)) controls.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        surface.addView(controls)
        setContentView(surface)
        export.busy.observe(this) { save.isEnabled = !it }
        export.message.observe(this) { status.text = it }
        video.setMediaController(MediaController(this).apply { setAnchorView(video) })
        video.setOnPreparedListener {
            video.seekTo(position)
            if (playWhenReady) video.start()
        }
        video.setOnErrorListener { _, _, _ ->
            status.text = "A prévia não abriu neste aparelho. Você pode salvar o MP4."
            true
        }
        video.setVideoPath(file.absolutePath)
    }

    override fun onPause() {
        if (::video.isInitialized && video.duration > 0) {
            position = video.currentPosition
            playWhenReady = video.isPlaying
            video.pause()
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::video.isInitialized && playWhenReady) video.start()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tempo", position)
        outState.putBoolean("tocando", playWhenReady)
    }
}
