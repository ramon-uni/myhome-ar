package br.com.myhomear

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.app.AlertDialog
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException

class ArActivity : Activity(), ArRenderer.Listener {
    private var session: Session? = null
    private var glView: ArGlSurfaceView? = null
    private var mapView: HouseMapView? = null
    private var statusView: TextView? = null
    private var installRequested = false
    private var contentReady = false
    private var glViewResumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
    }

    override fun onResume() {
        super.onResume()
        try {
            when (ArCoreApk.getInstance().requestInstall(this, !installRequested)) {
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    installRequested = true
                    return
                }
                ArCoreApk.InstallStatus.INSTALLED -> Unit
            }
            if (session == null) {
                val newSession = Session(this)
                session = newSession
                val config = Config(newSession).apply {
                    focusMode = Config.FocusMode.AUTO
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                }
                newSession.configure(config)
            }
            if (!contentReady) createContent()
            // Resume the GLSurfaceView first: its GLThread must be running before
            // the AR session starts producing camera frames.
            glView?.onResume()
            glViewResumed = glView != null
            session?.resume()
        } catch (e: UnavailableException) {
            showFatal("Não foi possível iniciar o ARCore: ${e.message ?: e.javaClass.simpleName}")
        } catch (e: CameraNotAvailableException) {
            showFatal("A câmera não está disponível. Feche outros aplicativos que possam estar usando a câmera e tente novamente.")
        } catch (e: Exception) {
            showFatal("Erro ao iniciar a câmera AR: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun createContent() {
        val frame = FrameLayout(this)
        glView = ArGlSurfaceView(this).also { view ->
            view.initializeRenderer(ArRenderer({ session }, this) { windowManager.defaultDisplay.rotation })
            frame.addView(view, FrameLayout.LayoutParams(-1, -1))
        }

        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 14)
            gravity = Gravity.TOP
        }
        statusView = TextView(this).apply {
            text = "Preparando rastreamento..."
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(12, 9, 12, 9)
            setBackgroundColor(0xB0000000.toInt())
        }
        overlay.addView(statusView)
        overlay.addView(TextView(this).apply {
            text = "INÍCIO: fique no círculo azul da sala, alinhe o topo do celular com o topo da planta e toque em Recalibrar início. Caminhe devagar."
            textSize = 11f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(10, 8, 10, 8)
            setBackgroundColor(0xA0000000.toInt())
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 6 })
        mapView = HouseMapView(this)
        val mapParams = LinearLayout.LayoutParams(dp(330), dp(244)).apply {
            gravity = Gravity.END
            topMargin = 12
        }
        overlay.addView(mapView, mapParams)

        overlay.addView(controlButton("Calibrar escala do mapa") { beginArScaleCalibration() }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })

        val spacer = View(this)
        overlay.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xB0000000.toInt())
            setPadding(6, 6, 6, 6)
        }
        controls.addView(controlButton("Recalibrar início") {
            Toast.makeText(this, "Volte ao círculo azul, alinhe o celular com o topo da planta e toque novamente.", Toast.LENGTH_LONG).show()
            glView?.queueEvent { glView?.renderer?.resetOrigin() }
        })
        controls.addView(controlButton("Voltar") { finish() })
        overlay.addView(controls)
        frame.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        contentReady = true
    }


    private fun beginArScaleCalibration() {
        val map = mapView ?: return
        Toast.makeText(this, "Toque em dois pontos nas extremidades de uma parede no minimapa.", Toast.LENGTH_LONG).show()
        map.beginScaleCalibration { pixelDistance ->
            val input = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                hint = "Ex.: 3,20"
                setSingleLine(true)
            }
            AlertDialog.Builder(this)
                .setTitle("Medida real da parede")
                .setMessage("Digite o comprimento real, em metros, da parede marcada.")
                .setView(input)
                .setNegativeButton("Cancelar") { _, _ -> map.cancelScaleCalibration() }
                .setPositiveButton("Salvar") { _, _ ->
                    val meters = input.text.toString().trim().replace(",", ".").toFloatOrNull()
                    if (meters == null || meters <= 0f || meters > 50f) {
                        map.cancelScaleCalibration()
                        Toast.makeText(this, "Medida inválida. Tente novamente.", Toast.LENGTH_LONG).show()
                    } else {
                        map.setPixelsPerMeter(pixelDistance / meters)
                        Toast.makeText(this, "Escala atualizada neste aparelho.", Toast.LENGTH_LONG).show()
                    }
                }
                .show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun controlButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(4, 2, 4, 2)
        }
    }

    private fun showFatal(message: String) {
        val text = TextView(this).apply {
            this.text = message + "\n\nToque em voltar para retornar ao início."
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF101820.toInt())
            addView(text)
            addView(Button(this@ArActivity).apply {
                this.text = "Voltar"
                setOnClickListener { finish() }
            })
        })
        contentReady = false
    }

    override fun onPause() {
        // Pause the AR session before stopping the GL thread so no frame is
        // submitted to a surface that is already shutting down.
        try { session?.pause() } catch (_: Exception) { }
        if (glViewResumed) {
            try { glView?.onPause() } catch (_: Exception) { }
            glViewResumed = false
        }
        super.onPause()
    }

    override fun onDestroy() {
        try { session?.close() } catch (_: Exception) { }
        session = null
        super.onDestroy()
    }

    override fun onPoseUpdate(xMeters: Float, forwardMeters: Float, headingRadians: Float, tracking: Boolean) {
        runOnUiThread {
            mapView?.updatePosition(xMeters, forwardMeters, headingRadians, tracking)
            statusView?.text = if (tracking) {
                "Rastreamento ativo • deslocamento relativo\nX %.1f m  •  frente %.1f m".format(xMeters, forwardMeters)
            } else {
                "Procurando referências visuais... mova o celular devagar"
            }
        }
    }
}
