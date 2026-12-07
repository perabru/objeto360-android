package br.com.pixelacademy.objeto360

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import br.com.pixelacademy.objeto360.motor.Malha
import br.com.pixelacademy.objeto360.motor.Vista
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class FilmPhase { CLOSED, OPENING, PREVIEW, SCANNING, FINALIZING, ERROR }

data class ScanResult(val views: List<Vista>, val mesh: Malha?, val film: File?, val detail: String)

/** A prévia pode ficar aberta sem que se grave qualquer imagem. Uma tomada começa somente em start(). */
internal class FilmCamera(
    private val owner: ComponentActivity,
    private val preview: PreviewView,
    private val onStatus: (FilmPhase, String) -> Unit,
    private val onProgress: (AutoScanProgress) -> Unit,
    private val onFinished: (ScanResult) -> Unit
) {
    private val main = ContextCompat.getMainExecutor(owner)
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val fallbackReading = AtomicBoolean(false)
    private val tracker = OrientationTracker(owner)
    private var provider: ProcessCameraProvider? = null
    private var cases: List<UseCase> = emptyList()
    private var video: VideoCapture<Recorder>? = null
    private var previewFrames = false
    @Volatile private var realtime = false
    @Volatile private var active: Take? = null
    private var generation = 0
    private var phase = FilmPhase.CLOSED
    private var closing = false
    private var destroyed = false

    private class Take {
        val engine = AutoScanEngine()
        @Volatile var accepting = true
        // Engine, progress and lastAnalysis are touched only on the sequential worker.
        var progress: AutoScanProgress? = null
        var lastAnalysis = -1000L
        var recording: Recording? = null
        var film: File? = null
        var filmDone = false
        var shape: ScanResult? = null
        var videoMessage = ""
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun open() {
        if (destroyed || owner.isFinishing || active != null || phase !in listOf(FilmPhase.CLOSED, FilmPhase.ERROR)) return
        if (ContextCompat.checkSelfPermission(owner, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            update(FilmPhase.ERROR, "Permita o acesso à câmera para começar.")
            return
        }
        closing = false
        val turn = ++generation
        update(FilmPhase.OPENING)
        val future = try { ProcessCameraProvider.getInstance(owner) } catch (e: Exception) {
            update(FilmPhase.ERROR, e.localizedMessage.orEmpty()); return
        }
        future.addListener({
            if (turn != generation || destroyed || closing) return@addListener
            try {
                val service = future.get()
                provider = service
                val back = CameraSelector.DEFAULT_BACK_CAMERA
                check(service.hasCamera(back)) { "Este aparelho não ofereceu uma câmera traseira." }
                val rotation = preview.display?.rotation ?: Surface.ROTATION_0
                val view = Preview.Builder().setTargetRotation(rotation).build().apply { setSurfaceProvider(preview.surfaceProvider) }
                val size = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(640, 480),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
                val analysis = ImageAnalysis.Builder().setTargetRotation(rotation).setResolutionSelector(size)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(worker, ::analyze)
                val qualities = QualitySelector.fromOrderedList(listOf(Quality.HD, Quality.SD),
                    FallbackStrategy.higherQualityOrLowerThan(Quality.HD))
                val recorder = Recorder.Builder().setQualitySelector(qualities).build()
                val capture = VideoCapture.withOutput(recorder).apply { targetRotation = rotation }
                // Algumas câmeras antigas expõem somente duas saídas simultâneas. Nelas lemos
                // o RGB já exibido no PreviewView ou, se não houver gravador, mantemos a análise.
                var bound: Camera? = null
                var failure: Exception? = null
                for (attempt in listOf(listOf(view, capture, analysis), listOf(view, capture), listOf(view, analysis))) {
                    try {
                        bound = service.bindToLifecycle(owner, back, *attempt.toTypedArray())
                        cases = attempt
                        break
                    } catch (e: IllegalArgumentException) {
                        service.unbind(*attempt.toTypedArray())
                        failure = e
                    }
                }
                val camera = bound ?: throw failure ?: IllegalStateException("Câmera indisponível.")
                realtime = runCatching { Camera2CameraInfo.from(camera.cameraInfo)
                    .getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
                    CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME }.getOrDefault(false)
                previewFrames = analysis !in cases
                video = if (capture in cases) capture else null
                update(FilmPhase.PREVIEW)
            } catch (e: Exception) {
                release()
                update(FilmPhase.ERROR, e.cause?.localizedMessage ?: e.localizedMessage.orEmpty())
            }
        }, main)
    }

    fun start() {
        if (phase != FilmPhase.PREVIEW || active != null || destroyed) return
        if (!tracker.start()) {
            update(FilmPhase.PREVIEW, "O celular não forneceu um sensor de orientação. Use a captura por fotos na bancada.")
            return
        }
        val take = Take()
        active = take
        val recorder = video?.output
        if (recorder != null) {
            var output: File? = null
            try {
                val dir = File(owner.filesDir, "filmagens")
                check(dir.isDirectory || dir.mkdirs())
                val file = File.createTempFile("captura-", ".mp4", dir)
                output = file
                val options = FileOutputOptions.Builder(file).build()
                take.recording = recorder.prepareRecording(owner.applicationContext, options).start(main) { event ->
                    if (event is VideoRecordEvent.Finalize) videoFinished(take, file, event)
                }
            } catch (_: Exception) {
                output?.delete()
                take.videoMessage = "Não foi possível guardar o vídeo."
                take.filmDone = true
            }
        } else {
            take.videoMessage = "Esta câmera permite escanear sem gravar o vídeo."
            take.filmDone = true
        }
        update(FilmPhase.SCANNING)
        if (previewFrames) handler.post(previewSampler)
    }

    private fun videoFinished(take: Take, file: File, event: VideoRecordEvent.Finalize) {
        val playable = event.error in listOf(VideoRecordEvent.Finalize.ERROR_NONE,
            VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE, VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
            VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED) && file.length() > 0 &&
            event.recordingStats.recordedDurationNanos > 0
        if (playable) take.film = file else {
            file.delete()
            take.videoMessage = "O vídeo não ficou disponível."
        }
        take.recording = null
        take.filmDone = true
        deliverIfReady(take)
    }

    private fun due(take: Take): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (!take.accepting || now - take.lastAnalysis < 220L) return false
        take.lastAnalysis = now
        return true
    }

    private fun analyze(image: ImageProxy) {
        try {
            val take = active ?: return
            if (!due(take)) return
            val pose = tracker.poseAt(if (realtime) image.imageInfo.timestamp else 0L)
            val pixels = image.toBitmap()
            try { offer(take, square(pixels, image.cropRect, image.imageInfo.rotationDegrees), pose) }
            finally { pixels.recycle() }
        } catch (_: RuntimeException) {
            // CameraX may close an already queued image during lifecycle changes.
        } finally { image.close() }
    }

    private val previewSampler = object : Runnable {
        override fun run() {
            val take = active ?: return
            if (!take.accepting || !previewFrames) return
            // TextureView readback must run on the UI thread; pixel conversion and fusion do not.
            if (preview.previewStreamState.value == PreviewView.StreamState.STREAMING &&
                fallbackReading.compareAndSet(false, true)) {
                val pose = tracker.poseAt(0L)
                val bitmap = runCatching { preview.bitmap }.getOrNull()
                if (bitmap == null) fallbackReading.set(false) else worker.execute {
                    try {
                        if (due(take)) offer(take, square(bitmap, Rect(0, 0, bitmap.width, bitmap.height), 0), pose)
                    } finally { bitmap.recycle(); fallbackReading.set(false) }
                }
            }
            handler.postDelayed(this, 350L)
        }
    }

    private fun square(source: Bitmap, crop: Rect, rotation: Int): Vista {
        val side = 160
        val scale = side.toFloat() / minOf(crop.width(), crop.height()).coerceAtLeast(1)
        val raster = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val transform = Matrix().apply {
            setTranslate(-crop.exactCenterX(), -crop.exactCenterY())
            postRotate(rotation.toFloat())
            postScale(scale, scale)
            postTranslate(side / 2f, side / 2f)
        }
        return try {
            Canvas(raster).drawBitmap(source, transform, Paint(Paint.FILTER_BITMAP_FLAG))
            VistaImagem.vista(raster, 0)
        } finally { raster.recycle() }
    }

    private fun offer(take: Take, frame: Vista, pose: ScanPose?) {
        if (!take.accepting) return
        val progress = take.engine.offer(frame, pose)
        take.progress = progress
        main.execute {
            if (active === take && take.accepting) {
                onProgress(progress)
                if (progress.complete) stop()
            }
        }
    }

    fun stop() {
        val take = active ?: return
        if (!take.accepting) return
        take.accepting = false
        handler.removeCallbacks(previewSampler)
        tracker.stop()
        update(FilmPhase.FINALIZING)
        take.recording?.stop()
        worker.execute {
            val progress = take.progress
            var detail = progress?.hint.orEmpty()
            val mesh = if (progress?.canFinish == true) try { take.engine.finish() } catch (e: Exception) {
                detail = e.localizedMessage ?: "Não foi possível reconstruir a superfície."
                null
            } else null
            val result = ScanResult(take.engine.views(), mesh, null, detail)
            main.execute {
                take.shape = result
                deliverIfReady(take)
            }
        }
    }

    private fun deliverIfReady(take: Take) {
        val result = take.shape ?: return
        if (!take.filmDone || active !== take) return
        active = null
        update(if (closing || destroyed || cases.isEmpty()) FilmPhase.CLOSED else FilmPhase.PREVIEW)
        onFinished(result.copy(film = take.film, detail = listOf(result.detail, take.videoMessage)
            .filter { it.isNotBlank() }.joinToString(" ")))
        if (destroyed) worker.shutdown()
    }

    fun close() {
        closing = true
        ++generation
        if (active != null) stop() else update(FilmPhase.CLOSED)
        release()
    }

    fun destroy() {
        destroyed = true
        close()
        if (active == null) worker.shutdown()
    }

    private fun release() {
        (cases.firstOrNull { it is ImageAnalysis } as? ImageAnalysis)?.clearAnalyzer()
        if (cases.isNotEmpty()) provider?.unbind(*cases.toTypedArray())
        cases = emptyList()
        provider = null
        video = null
        previewFrames = false
    }

    private fun update(next: FilmPhase, message: String = "") {
        phase = next
        if (!destroyed && !owner.isFinishing) onStatus(next, message)
    }
}
