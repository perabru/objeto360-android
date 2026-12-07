package br.com.pixelacademy.objeto360

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private var posicao = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        posicao = savedInstanceState?.getInt("posicao") ?: 0
        val bancada = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
        }
        bancada.addView(TextView(this).apply {
            text = "Objeto360"
            textSize = 32f
        })
        bancada.addView(TextView(this).apply {
            text = "Primeira bancada • o celular fica fixo e a peça gira na base."
            textSize = 18f
        })
        val angulo = TextView(this).apply { textSize = 26f }
        fun mostrar() { angulo.text = "Posição ${posicao + 1} de 8 · ${posicao * 45}°" }
        mostrar()
        bancada.addView(angulo)
        bancada.addView(Button(this).apply {
            text = "Próxima posição"
            setOnClickListener { posicao = (posicao + 1) % 8; mostrar() }
        })
        setContentView(bancada)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("posicao", posicao)
        super.onSaveInstanceState(outState)
    }
}
