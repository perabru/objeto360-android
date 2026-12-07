package br.com.pixelacademy.objeto360

import br.com.pixelacademy.objeto360.motor.Vista
import kotlin.math.abs

/**
 * Estima o fundo nas margens de cada linha. A parede e o tampo da mesa podem ter
 * cores diferentes; somente a componente central destacada entra no volume.
 */
internal object SubjectMask {
    fun find(view: Vista): BooleanArray? {
        val n = view.largura
        val pixels = view.pixels
        val raw = BooleanArray(n * n)
        val band = (n / 24).coerceIn(3, 8)
        val left = IntArray(3)
        val right = IntArray(3)
        val values = IntArray(band)
        for (y in 0 until n) {
            for (channel in 0..2) {
                val shift = channel * 8
                for (i in 0 until band) values[i] = (pixels[y * n + i] ushr shift) and 255
                values.sort()
                left[channel] = values[band / 2]
                for (i in 0 until band) values[i] = (pixels[(y + 1) * n - 1 - i] ushr shift) and 255
                values.sort()
                right[channel] = values[band / 2]
            }
            for (x in 0 until n) {
                val color = pixels[y * n + x]
                var diff = 0
                for (channel in 0..2) {
                    val bg = left[channel] + (right[channel] - left[channel]) * x / (n - 1)
                    val d = ((color ushr (channel * 8)) and 255) - bg
                    diff += d * d
                }
                raw[y * n + x] = diff > 48 * 48
            }
        }

        // Comprime ruídos isolados da câmera e pequenas lacunas no contorno.
        val clean = raw.copyOf()
        for (y in 1 until n - 1) for (x in 1 until n - 1) {
            val i = y * n + x
            var neighbors = 0
            for (dy in -1..1) for (dx in -1..1) if (raw[i + dy * n + dx]) neighbors++
            clean[i] = neighbors >= 5
        }
        val queue = IntArray(n * n)
        var selected: IntArray? = null
        var nextArea = 0
        var totalForeground = 0
        for (seed in clean.indices) {
            if (!clean[seed]) continue
            var head = 0
            var tail = 1
            queue[0] = seed
            clean[seed] = false
            var border = false
            var sumX = 0
            var sumY = 0
            while (head < tail) {
                val i = queue[head++]
                val x = i % n
                val y = i / n
                sumX += x
                sumY += y
                if (x < 2 || y < 2 || x >= n - 2 || y >= n - 2) border = true
                fun include(k: Int) {
                    if (clean[k]) {
                        clean[k] = false
                        queue[tail++] = k
                    }
                }
                if (x > 0) include(i - 1)
                if (x < n - 1) include(i + 1)
                if (y > 0) include(i - n)
                if (y < n - 1) include(i + n)
            }
            totalForeground += tail
            if (border || tail < n * n / 100 || tail > n * n * .76) continue
            val cx = sumX.toDouble() / tail / n
            val cy = sumY.toDouble() / tail / n
            if (abs(cx - .5) > .32 || abs(cy - .5) > .32) continue
            if (tail > (selected?.size ?: 0)) {
                nextArea = selected?.size ?: 0
                selected = queue.copyOf(tail)
            } else nextArea = maxOf(nextArea, tail)
        }
        val best = selected ?: return null
        if (best.size < totalForeground * .55 || nextArea > best.size * .55) return null
        return BooleanArray(n * n).also { out -> best.forEach { out[it] = true } }
    }
}
