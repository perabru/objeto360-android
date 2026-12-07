package br.com.pixelacademy.objeto360

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.File

/** Lê os quadros intermediários de um GOP em ordem quando a busca isolada do retriever falha. */
internal object SequentialFilmFrames {
    fun decode(file: File, rotation: Int, times: List<Long>): MutableMap<Long, Bitmap> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val frames = mutableMapOf<Long, Bitmap>()
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            // O recorte abaixo aplica a rotação do contêiner uma única vez, sobre os pixels do sensor.
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val missing = times.toMutableSet()
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            var progressAt = SystemClock.elapsedRealtime()
            while (missing.isNotEmpty()) {
                check(SystemClock.elapsedRealtime() - progressAt < 30_000L) { "O Android interrompeu a leitura dos quadros do vídeo." }
                if (!inputEnded) {
                    val input = decoder.dequeueInputBuffer(10_000)
                    if (input >= 0) {
                        val buffer = requireNotNull(decoder.getInputBuffer(input))
                        buffer.clear()
                        val length = extractor.readSampleData(buffer, 0)
                        if (length < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(input, 0, length, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        progressAt = SystemClock.elapsedRealtime()
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 10_000)
                if (output >= 0) {
                    try {
                        val time = info.presentationTimeUs / 1000
                        if (info.size > 0 && time in missing) {
                            val image = requireNotNull(decoder.getOutputImage(output)) { "O decodificador não expôs o quadro em YUV." }
                            try { frames[time] = square(image, rotation, decoder.getOutputFormat(output)) } finally { image.close() }
                            missing.remove(time)
                        }
                    } finally {
                        decoder.releaseOutputBuffer(output, false)
                    }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    progressAt = SystemClock.elapsedRealtime()
                }
            }
            check(missing.isEmpty()) { "Faltaram quadros de vídeo durante a decodificação da volta." }
            return frames
        } catch (e: Exception) {
            frames.values.forEach(Bitmap::recycle)
            throw e
        } finally {
            try { codec?.release() } finally { extractor.release() }
        }
    }

    private class Pixels(plane: Image.Plane) {
        private val buffer = plane.buffer
        private val origin = buffer.position()
        private val row = plane.rowStride
        private val pixel = plane.pixelStride
        fun get(x: Int, y: Int) = buffer.get(origin + row * y + pixel * x).toInt() and 255
    }

    private fun square(image: Image, rotation: Int, format: MediaFormat): Bitmap {
        require(image.format == ImageFormat.YUV_420_888 && image.planes.size == 3) { "Formato de quadro YUV indisponível." }
        val crop = image.cropRect
        val side = minOf(crop.width(), crop.height())
        val left = crop.left + (crop.width() - side) / 2
        val top = crop.top + (crop.height() - side) / 2
        val size = VistaImagem.TAMANHO
        val ys = Pixels(image.planes[0])
        val us = Pixels(image.planes[1])
        val vs = Pixels(image.planes[2])
        val data = IntArray(size * size)
        val full = format.containsKey(MediaFormat.KEY_COLOR_RANGE) &&
            format.getInteger(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL
        val hd = format.containsKey(MediaFormat.KEY_COLOR_STANDARD) &&
            format.getInteger(MediaFormat.KEY_COLOR_STANDARD) == MediaFormat.COLOR_STANDARD_BT709
        // Matriz YCbCr do quadro em ponto fixo (fator 256).
        val rV = if (full) { if (hd) 403 else 359 } else { if (hd) 459 else 409 }
        val gU = if (full) { if (hd) 48 else 88 } else { if (hd) 55 else 100 }
        val gV = if (full) { if (hd) 120 else 183 } else { if (hd) 136 else 208 }
        val bU = if (full) { if (hd) 475 else 454 } else { if (hd) 541 else 516 }
        for (y in 0 until size) for (x in 0 until size) {
            val u = (2 * x + 1) * side / (2 * size)
            val v = (2 * y + 1) * side / (2 * size)
            val px = left + when (rotation) { 90 -> v; 180 -> side - 1 - u; 270 -> side - 1 - v; else -> u }
            val py = top + when (rotation) { 90 -> side - 1 - u; 180 -> side - 1 - v; 270 -> u; else -> v }
            val yy = ys.get(px, py)
            val lum = if (full) yy * 256 else (yy - 16) * 298
            val cb = us.get(px / 2, py / 2) - 128
            val cr = vs.get(px / 2, py / 2) - 128
            val red = ((lum + rV * cr + 128) shr 8).coerceIn(0, 255)
            val green = ((lum - gU * cb - gV * cr + 128) shr 8).coerceIn(0, 255)
            val blue = ((lum + bU * cb + 128) shr 8).coerceIn(0, 255)
            data[y * size + x] = 0xff000000.toInt() or (red shl 16) or (green shl 8) or blue
        }
        return Bitmap.createBitmap(data, size, size, Bitmap.Config.ARGB_8888)
    }
}
