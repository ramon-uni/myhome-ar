package br.com.myhomear

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun showHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF101820.toInt())
        }
        root.addView(TextView(this).apply {
            text = "MyHome AR"
            textSize = 32f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Seu mapa. Sua casa. Sua orientação."
            textSize = 15f
            setTextColor(0xFFB8C5D1.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        })
        root.addView(actionButton("Abrir mapa da casa") { showMap() })
        root.addView(actionButton("Iniciar navegação AR") { openArMode() })
        root.addView(TextView(this).apply {
            text = "Protótipo em desenvolvimento • planta esquemática"
            textSize = 12f
            setTextColor(0xFF91A1B1.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        })
        setContentView(root)
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 16f
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 10, 0, 10) }
    }

    private fun showMap() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFF101820.toInt())
        }
        page.addView(TextView(this).apply {
            text = "PLANTA DA CASA"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
        })
        page.addView(TextView(this).apply {
            text = "Apartamento • 78 m² (área informada)\n\n" +
                "┌──────────────┬───────────┐\n" +
                "│ QUARTO 01    │ QUARTO 02 │\n" +
                "├──────────────┴─────┬─────┤\n" +
                "│ CORREDOR           │     │\n" +
                "├────────────────────┤     │\n" +
                "│ SALA               │     │\n" +
                "├────────────────────┴─────┤\n" +
                "│ COZINHA / LAVANDERIA     │\n" +
                "└──────────────────────────┘\n\n" +
                "Início de calibração: sala\n" +
                "Mapa ilustrativo, sem escala real."
            textSize = 15f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFE5EAF0.toInt())
            setPadding(0, 28, 0, 28)
        })
        page.addView(actionButton("Voltar") { showHome() })
        setContentView(page)
    }

    private fun openArMode() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 100)
            return
        }
        val availability = try {
            ArCoreApk.getInstance().checkAvailability(this)
        } catch (_: Exception) {
            null
        }
        if (availability == null || !availability.isSupported) {
            Toast.makeText(this, "Este aparelho não confirmou suporte ao ARCore: $availability", Toast.LENGTH_LONG).show()
            return
        }
        startActivity(Intent(this, ArActivity::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) openArMode()
            else Toast.makeText(this, "A câmera é necessária para a navegação AR.", Toast.LENGTH_LONG).show()
        }
    }
}
