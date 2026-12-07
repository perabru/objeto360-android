package br.com.pixelacademy.objeto360

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File

enum class CaptureStage { CLOSED, OPENING, READY, TAKING }

class CaptureController(
    private val owner: ComponentActivity,
    private val previewView: PreviewView,
    private val onState: (CaptureStage, String) -> Unit
) {
    var stage = CaptureStage.CLOSED
        private set
    private var binding: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var still: ImageCapture? = null
    private var generation = 0
    private val main = ContextCompat.getMainExecutor(owner)
    private fun set(next: CaptureStage, message: String) {
        stage = next
        if (!owner.isDestroyed) onState(next, message)
    }
    @Suppress("DEPRECATION") // A mesma proporção de sensor nas duas saídas mantém o recorte central alinhado.
    fun open() {
        if (stage != CaptureStage.CLOSED) return
        if (ContextCompat.checkSelfPermission(owner, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            set(CaptureStage.CLOSED, "Conceda acesso à câmera para fotografar.")
            return
        }
        val turn = ++generation
        set(CaptureStage.OPENING, "Abrindo a câmera traseira…")
        val future = ProcessCameraProvider.getInstance(owner)
        future.addListener({
            if (turn != generation || owner.isDestroyed || owner.isFinishing) return@addListener
            try {
                val service = future.get()
                check(service.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) { "Câmera traseira indisponível." }
                val p = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).build()
                p.setSurfaceProvider(previewView.surfaceProvider)
                val photo = ImageCapture.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                service.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, p, photo)
                preview = p
                still = photo
                binding = service
                set(CaptureStage.READY, "Câmera pronta. Alinhe o eixo da base à linha vertical.")
            } catch (e: Exception) {
                set(CaptureStage.CLOSED, "A câmera não abriu. ${e.cause?.localizedMessage ?: e.localizedMessage}")
            }
        }, main)
    }
    fun take(onFile: (File) -> Unit) {
        val photo = still ?: return
        if (stage != CaptureStage.READY) return
        val turn = generation
        val output = try {
            File.createTempFile("vista-", ".jpg", owner.cacheDir)
        } catch (e: java.io.IOException) {
            set(CaptureStage.READY, "Não foi possível reservar espaço para a foto. ${e.localizedMessage}")
            return
        }
        photo.targetRotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
        set(CaptureStage.TAKING, "Registrando a vista…")
        photo.takePicture(ImageCapture.OutputFileOptions.Builder(output).build(), main,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    if (turn != generation) { output.delete(); return }
                    set(CaptureStage.READY, "Foto registrada. Confira a silhueta.")
                    onFile(output)
                }
                override fun onError(exception: ImageCaptureException) {
                    output.delete()
                    if (turn == generation) set(CaptureStage.READY, "Falha na captura. ${exception.localizedMessage}")
                }
            })
    }
    fun close() {
        generation++
        preview?.let { binding?.unbind(it) }
        still?.let { binding?.unbind(it) }
        preview = null
        still = null
        binding = null
        set(CaptureStage.CLOSED, "Monte a bancada e abra a câmera quando estiver pronto.")
    }
}
