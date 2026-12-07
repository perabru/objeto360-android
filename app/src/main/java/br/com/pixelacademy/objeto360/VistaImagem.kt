package br.com.pixelacademy.objeto360

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import br.com.pixelacademy.objeto360.motor.Mascara
import br.com.pixelacademy.objeto360.motor.Vista
import java.io.File

object VistaImagem {
    const val TAMANHO = 192
    fun preparar(foto: File): Bitmap {
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(foto.path, info)
        require(info.outWidth > 0 && info.outHeight > 0) { "Arquivo de foto ilegível." }
        var sample = 1
        while (minOf(info.outWidth, info.outHeight) / (2 * sample) >= TAMANHO) sample *= 2
        val bitmap = requireNotNull(BitmapFactory.decodeFile(foto.path, BitmapFactory.Options().apply { inSampleSize = sample })) {
            "Não foi possível decodificar a imagem."
        }
        val exif = ExifInterface(foto.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        val matrix = Matrix().apply {
            when (exif) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }
                8 -> setRotate(-90f)
            }
        }
        val lado = minOf(bitmap.width, bitmap.height)
        val quadrada = Bitmap.createBitmap(bitmap, (bitmap.width-lado)/2, (bitmap.height-lado)/2, lado, lado, matrix, true)
        val reduzida = Bitmap.createScaledBitmap(quadrada, TAMANHO, TAMANHO, true)
        if (quadrada !== reduzida) quadrada.recycle()
        if (bitmap !== quadrada && bitmap !== reduzida) bitmap.recycle()
        return reduzida
    }
    fun vista(bitmap: Bitmap, angulo: Int): Vista {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return Vista(angulo.toDouble(), bitmap.width, bitmap.height, pixels)
    }
    fun foto(vista: Vista): Bitmap = Bitmap.createBitmap(vista.pixels, vista.largura, vista.altura, Bitmap.Config.ARGB_8888)
    fun silhueta(mascara: Mascara): Bitmap {
        val pixels = IntArray(mascara.pixels.size) { if (mascara.pixels[it]) 0xff11796d.toInt() else 0xfff0f4ed.toInt() }
        return Bitmap.createBitmap(pixels, mascara.largura, mascara.altura, Bitmap.Config.ARGB_8888)
    }
}
