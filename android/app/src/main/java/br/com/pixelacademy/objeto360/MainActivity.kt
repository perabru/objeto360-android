package br.com.pixelacademy.objeto360

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import br.com.pixelacademy.objeto360.motor.MotorVisual
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bancada = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
        }
        bancada.addView(TextView(this).apply { text = "Objeto360 · Motor Kotlin"; textSize = 30f })
        bancada.addView(TextView(this).apply {
            text = "Examine duas caixas assimétricas geradas no aparelho. O motor cruza oito silhuetas sintéticas em uma grade de 40 células por eixo."
            textSize = 18f
        })
        val resultado = TextView(this).apply { textSize = 20f }
        val gerar = Button(this).apply { text = "Reconstruir exemplo sintético" }
        gerar.setOnClickListener {
            gerar.isEnabled = false
            resultado.text = "Calculando…"
            worker.execute {
                val mensagem = runCatching {
                    val vistas = MotorVisual.exemploSintetico(8, 192)
                    val malha = MotorVisual.reconstruir(vistas, resolucao = 40, tolerancia = 48)
                    "${vistas.size} vistas · ${malha.vertices.size} vértices · ${malha.faces.size} triângulos. Escala relativa."
                }.getOrElse { "Não foi possível reconstruir. ${it.localizedMessage}" }
                runOnUiThread {
                    if (!isDestroyed) { resultado.text = mensagem; gerar.isEnabled = true }
                }
            }
        }
        bancada.addView(gerar)
        bancada.addView(resultado)
        setContentView(bancada)
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
