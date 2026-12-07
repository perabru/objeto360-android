package br.com.pixelacademy.objeto360

import android.Manifest
import android.content.pm.PackageManager
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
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
import java.io.File
import java.util.concurrent.TimeUnit

enum class FilmPhase { CLOSED, OPENING, RECORDING, FINALIZING, ERROR }

data class FilmStatus(val phase: FilmPhase, val elapsedMs: Long, val message: String)

/** Entrada e eventos CameraX na thread principal. O vídeo usa a câmera somente enquanto esta tela está aberta. */
class FilmCamera(
    private val owner: ComponentActivity,
    private val preview: PreviewView,
    private val onUpdate: (FilmStatus) -> Unit,
    private val onFinished: (file: File, durationMs: Long, complete: Boolean) -> Unit
) {
    private val main = ContextCompat.getMainExecutor(owner)
    private var provider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null
    private var videoUseCase: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var generation = 0
    private var status = FilmStatus(FilmPhase.CLOSED, 0, "")

    fun open() {
        if (status.phase !in setOf(FilmPhase.CLOSED, FilmPhase.ERROR) || owner.isFinishing || owner.isDestroyed) return
        if (ContextCompat.checkSelfPermission(owner, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            update(FilmPhase.ERROR, 0, "Permita o acesso à câmera para começar.")
            return
        }
        val turn = ++generation
        update(FilmPhase.OPENING, 0, "Abrindo a câmera…")
        val future = try {
            ProcessCameraProvider.getInstance(owner)
        } catch (e: Exception) {
            fail(e)
            return
        }
        future.addListener({
            if (turn != generation || owner.isDestroyed || owner.isFinishing) return@addListener
            var output: File? = null
            try {
                val service = future.get()
                val back = CameraSelector.DEFAULT_BACK_CAMERA
                check(service.hasCamera(back)) { "Câmera traseira indisponível." }
                val rotation = preview.display?.rotation ?: Surface.ROTATION_0
                val framing = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build()
                val view = Preview.Builder().setTargetRotation(rotation).setResolutionSelector(framing).build()
                view.setSurfaceProvider(preview.surfaceProvider)
                val qualities = QualitySelector.fromOrderedList(
                    listOf(Quality.HD, Quality.SD), FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                )
                val recorder = Recorder.Builder().setQualitySelector(qualities).build()
                val video = VideoCapture.withOutput(recorder).apply { targetRotation = rotation }
                provider = service
                previewUseCase = view
                videoUseCase = video
                service.bindToLifecycle(owner, back, view, video)
                val folder = File(owner.filesDir, "filmagens")
                check(folder.isDirectory || folder.mkdirs()) { "Não foi possível preparar a pasta de vídeos." }
                val file = File.createTempFile("captura-", ".mp4", folder)
                output = file
                val options = FileOutputOptions.Builder(file).apply {
                    setDurationLimitMillis(CaptureTimeline.END_MS)
                }.build()
                recording = recorder.prepareRecording(owner.applicationContext, options).start(main) { event ->
                    handle(turn, file, event)
                }
            } catch (e: Exception) {
                output?.delete()
                releaseCamera()
                fail(e)
            }
        }, main)
    }

    fun stop() {
        val current = recording
        if (current == null) {
            if (status.phase == FilmPhase.OPENING) close()
            return
        }
        if (status.phase == FilmPhase.FINALIZING) return
        update(FilmPhase.FINALIZING, status.elapsedMs, "Salvando a filmagem…")
        current.stop()
    }

    fun close() {
        if (recording != null) {
            stop()
            releaseCamera()
        } else {
            ++generation
            releaseCamera()
            if (status.phase != FilmPhase.CLOSED) update(FilmPhase.CLOSED, 0, "Câmera fechada.")
        }
    }

    private fun handle(turn: Int, file: File, event: VideoRecordEvent) {
        if (turn != generation) return
        val duration = TimeUnit.NANOSECONDS.toMillis(event.recordingStats.recordedDurationNanos)
        if (event is VideoRecordEvent.Finalize) {
            recording = null
            releaseCamera()
            val usable = when (event.error) {
                VideoRecordEvent.Finalize.ERROR_NONE,
                VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
                VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
                VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
                VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> true
                else -> false
            }
            if (usable && duration > 0 && file.length() > 0) {
                val complete = CaptureTimeline.reachedLastView(duration,
                    durationLimitReached = event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED)
                update(FilmPhase.CLOSED, duration, if (complete) "Filmagem concluída." else "Trecho gravado.")
                // A Activity pode já ter saído. A entrega ao armazenamento continua válida.
                onFinished(file, duration, complete)
            } else {
                file.delete()
                val message = when (event.error) {
                    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE -> "Libere espaço no aparelho e tente novamente."
                    VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA,
                    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> "A captura terminou antes do primeiro quadro. Tente novamente."
                    else -> "Não foi possível concluir o vídeo. Tente gravar novamente."
                }
                update(FilmPhase.ERROR, duration, message)
            }
        } else if (status.phase != FilmPhase.FINALIZING) {
            update(FilmPhase.RECORDING, duration, CaptureTimeline.instruction(duration))
            if (duration >= CaptureTimeline.END_MS) stop()
        }
    }

    private fun releaseCamera() {
        val view = previewUseCase
        val video = videoUseCase
        if (view != null && video != null) provider?.unbind(view, video)
        provider = null
        previewUseCase = null
        videoUseCase = null
    }

    private fun update(phase: FilmPhase, elapsedMs: Long, message: String) {
        status = FilmStatus(phase, elapsedMs, message)
        if (!owner.isDestroyed && !owner.isFinishing) onUpdate(status)
    }

    private fun fail(error: Exception) {
        val reason = error.cause?.localizedMessage ?: error.localizedMessage
        update(FilmPhase.ERROR, 0, "A câmera não iniciou a gravação. ${reason.orEmpty()}".trim())
    }
}
