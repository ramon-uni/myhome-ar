package br.com.myhomear

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun showHome() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF101820.toInt())
        }
        val title = TextView(this).apply {
            text = "MyHome AR"
            textSize = 32f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Seu mapa. Sua casa. Sua orientação."
            textSize = 15f
            setTextColor(0xFFB8C5D1.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 32)
        }
        status = TextView(this).apply {
            text = "Protótipo inicial • mapa esquemático"
            textSize = 13f
            setTextColor(0xFFB8C5D1.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 24)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(actionButton("Abrir mapa da casa") { showMap() })
        root.addView(actionButton("Modo câmera AR") { openArMode() })
        root.addView(status)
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
                "● Início estimado: sala\n" +
                "Planta ilustrativa, ainda sem escala real."
            textSize = 16f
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

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFF101820.toInt())
        }
        page.addView(TextView(this).apply {
            text = "MODO AR"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
        })
        page.addView(TextView(this).apply {
            text = when {
                availability == null -> "Não foi possível consultar o ARCore."
                availability.isSupported -> "ARCore compatível. A próxima etapa implementará a câmera, rastreamento e posição no mapa."
                else -> "Este aparelho/versão ainda não confirmou suporte ao ARCore: $availability"
            } + "\n\nNesta versão inicial, o modo AR é apenas uma verificação de compatibilidade; o rastreamento ainda não está implementado."
            textSize = 16f
            setTextColor(0xFFB8C5D1.toInt())
            setPadding(0, 24, 0, 24)
        })
        page.addView(actionButton("Voltar") { showHome() })
        setContentView(page)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) openArMode()
            else Toast.makeText(this, "A câmera é necessária para o modo AR.", Toast.LENGTH_LONG).show()
        }
    }
}
