package br.com.pixelacademy.objeto360

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.Closeable
import java.io.File

/** O retriever aplica a orientação de exibição do MP4 antes do recorte quadrado usado pelo visor. */
internal class FilmFrames(private val file: File) : Closeable {
    private val video = MediaMetadataRetriever()
    val durationMs: Long
    private val rotation: Int
    private var planned = emptyList<Long>()
    private var sequential = false
    private var decoded: MutableMap<Long, Bitmap>? = null

    init {
        try {
            video.setDataSource(file.path)
            require(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                "A filmagem não contém uma faixa de vídeo."
            }
            rotation = video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            durationMs = video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            require(durationMs > 0) { "A filmagem terminou antes do primeiro quadro válido." }
        } catch (e: Exception) {
            video.release()
            throw e
        }
    }

    fun scanTimes(): List<Long>? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            extractor.selectTrack(track)
            val timestamps = ArrayList<Long>()
            while (extractor.sampleTime >= 0) {
                timestamps.add(extractor.sampleTime / 1000)
                if (!extractor.advance()) break
            }
            val times = FilmFrameChecks.sampleTimes(durationMs, timestamps) ?: return null
            planned = times
            sequential = timestamps.size * 1000L < durationMs * 3
            return times
        } finally {
            extractor.release()
        }
    }

    fun squareAt(timeMs: Long): Bitmap {
        require(timeMs in 0 until durationMs) { "A filmagem terminou antes de registrar todos os ângulos." }
        // CLOSEST busca o quadro do instante indicado, inclusive entre dois quadros-chave.
        val timeUs = timeMs * 1000
        val mode = MediaMetadataRetriever.OPTION_CLOSEST
        val frame = if (sequential) null else try {
            if (Build.VERSION.SDK_INT >= 27) video.getScaledFrameAtTime(timeUs, mode, 512, 512)
            else video.getFrameAtTime(timeUs, mode)
        } catch (_: RuntimeException) { null }
        if (frame == null) {
            sequential = true
            val frames = decoded ?: SequentialFilmFrames.decode(file, rotation, planned.filter { it >= timeMs }).also { decoded = it }
            return requireNotNull(frames.remove(timeMs)) { "O Android não conseguiu ler o quadro em ${timeMs / 1000} s." }
        }
        try {
            val side = minOf(frame.width, frame.height)
            val left = (frame.width - side) / 2
            val top = (frame.height - side) / 2
            val size = VistaImagem.TAMANHO
            val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            Canvas(square).drawBitmap(frame, Rect(left, top, left + side, top + side),
                Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
            return square
        } finally {
            frame.recycle()
        }
    }

    override fun close() {
        decoded?.values?.forEach(Bitmap::recycle)
        video.release()
    }
}
