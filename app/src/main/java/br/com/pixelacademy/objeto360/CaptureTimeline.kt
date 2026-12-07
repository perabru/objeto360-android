package br.com.pixelacademy.objeto360

/** Tempos da mídia (não do relógio da tela), compartilhados pela guia e pelo extrator de quadros. */
object CaptureTimeline {
    const val PREPARE_MS = 4_000L
    const val STEP_MS = 5_000L
    const val END_MS = PREPARE_MS + 8 * STEP_MS
    private const val TURN_MS = 2_500L
    private const val SAMPLE_OFFSET_MS = 3_850L
    private const val FRAME_MARGIN_MS = 250L
    val SAMPLE_MS = List(8) { PREPARE_MS + it * STEP_MS + SAMPLE_OFFSET_MS }

    fun angleAt(ms: Long): Int =
        ((ms.coerceIn(PREPARE_MS, END_MS) - PREPARE_MS) / STEP_MS).toInt().coerceAtMost(7)

    fun completedViews(ms: Long): Int = SAMPLE_MS.count { ms >= it + FRAME_MARGIN_MS }

    // O limite do gravador pode cair entre quadros. O decodificador confere a janela final no MP4.
    fun reachedLastView(lastFrameMs: Long, durationLimitReached: Boolean): Boolean =
        durationLimitReached || completedViews(lastFrameMs) == SAMPLE_MS.size

    fun instruction(ms: Long): String {
        if (ms < PREPARE_MS) return "Enquadre a peça e mantenha o celular fixo."
        if (ms >= END_MS) return "Volta concluída."
        val angle = angleAt(ms) * 45
        if (angle == 0) return "Deixe a frente da peça voltada para a câmera."
        val stepTime = (ms - PREPARE_MS) % STEP_MS
        return if (stepTime < TURN_MS) "Gire a base no sentido anti-horário até ${angle}°."
        else "Segure a base parada em ${angle}°."
    }
}
