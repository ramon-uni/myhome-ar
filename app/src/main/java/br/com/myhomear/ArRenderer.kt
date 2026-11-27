package br.com.myhomear

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ArGlSurfaceView(context: android.content.Context) : GLSurfaceView(context) {
    lateinit var renderer: ArRenderer
        private set

    fun initializeRenderer(value: ArRenderer) {
        renderer = value
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        super.setRenderer(value)
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY)
    }
}

class ArRenderer(
    private val sessionProvider: () -> Session?,
    private val listener: Listener,
    private val displayRotationProvider: () -> Int
) : GLSurfaceView.Renderer {
    interface Listener {
        fun onPoseUpdate(xMeters: Float, forwardMeters: Float, headingRadians: Float, tracking: Boolean)
    }

    private var textureId = -1
    private var cameraTextureNamesSet = false
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var program = 0
    private var positionHandle = 0
    private var texCoordHandle = 0
    private var textureHandle = 0
    private lateinit var vertices: FloatBuffer
    private lateinit var screenCoordinates: FloatBuffer
    private lateinit var cameraTexCoordinates: FloatBuffer
    private var originSet = false
    private var originX = 0f
    private var originZ = 0f
    private var originYaw = 0f
    private var lastCallback = 0L

    fun resetOrigin() {
        originSet = false
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)

        // ARCore camera background shader: use the UV coordinates transformed
        // by Frame.transformCoordinates2d directly, without applying a second matrix.
        val vertexShader = """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() {
                gl_Position = a_Position;
                v_TexCoord = a_TexCoord;
            }
        """.trimIndent()
        val fragmentShader = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            varying vec2 v_TexCoord;
            void main() {
                gl_FragColor = texture2D(sTexture, v_TexCoord);
            }
        """.trimIndent()

        program = createProgram(vertexShader, fragmentShader)
        positionHandle = GLES20.glGetAttribLocation(program, "a_Position")
        texCoordHandle = GLES20.glGetAttribLocation(program, "a_TexCoord")
        textureHandle = GLES20.glGetUniformLocation(program, "sTexture")

        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        vertices = floatBuffer(quad)
        screenCoordinates = floatBuffer(quad)
        cameraTexCoordinates = floatBuffer(FloatArray(8))

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        // ARCore camera texture names are assigned in onDrawFrame, after the
        // Session is resumed. Reassign after every EGL context recreation.
        cameraTextureNamesSet = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        GLES20.glViewport(0, 0, width, height)
        updateDisplayGeometry()
    }

    private fun updateDisplayGeometry() {
        val session = sessionProvider() ?: return
        if (surfaceWidth <= 0 || surfaceHeight <= 0) return
        try {
            session.setDisplayGeometry(displayRotationProvider(), surfaceWidth, surfaceHeight)
        } catch (e: Exception) {
            Log.e("MyHomeAR", "Falha ao atualizar geometria da tela AR", e)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val session = sessionProvider() ?: return
        try {
            if (!cameraTextureNamesSet) {
                session.setCameraTextureNames(intArrayOf(textureId))
                cameraTextureNamesSet = true
            }
            updateDisplayGeometry()
            val frame = session.update()
            drawCamera(frame)

            val camera = frame.camera
            val now = System.currentTimeMillis()
            if (now - lastCallback > 100L) {
                lastCallback = now
                if (camera.trackingState == TrackingState.TRACKING) {
                    val pose = camera.pose
                    val t = pose.translation
                    val q = pose.rotationQuaternion
                    val yaw = atan2(2f * (q[3] * q[1] + q[0] * q[2]), 1f - 2f * (q[1] * q[1] + q[2] * q[2]))
                    if (!originSet) {
                        originX = t[0]
                        originZ = t[2]
                        originYaw = yaw
                        originSet = true
                    }
                    val dx = t[0] - originX
                    val dz = t[2] - originZ
                    val localX = cos(originYaw) * dx - sin(originYaw) * dz
                    val localForward = sin(originYaw) * dx + cos(originYaw) * dz
                    var heading = yaw - originYaw
                    while (heading > Math.PI) heading -= (2f * Math.PI).toFloat()
                    while (heading < -Math.PI) heading += (2f * Math.PI).toFloat()
                    listener.onPoseUpdate(localX, localForward, heading, true)
                } else {
                    listener.onPoseUpdate(0f, 0f, 0f, false)
                }
            }
        } catch (_: com.google.ar.core.exceptions.NotYetAvailableException) {
            // Camera image is not ready on this frame; the next frame will retry.
        } catch (_: com.google.ar.core.exceptions.CameraNotAvailableException) {
            listener.onPoseUpdate(0f, 0f, 0f, false)
        } catch (e: Exception) {
            Log.e("MyHomeAR", "Falha ao atualizar/renderizar frame AR", e)
            listener.onPoseUpdate(0f, 0f, 0f, false)
        }
    }

    private fun drawCamera(frame: com.google.ar.core.Frame) {
        screenCoordinates.position(0)
        cameraTexCoordinates.position(0)
        frame.transformCoordinates2d(
            Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
            screenCoordinates,
            Coordinates2d.TEXTURE_NORMALIZED,
            cameraTexCoordinates
        )

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(textureHandle, 0)

        vertices.position(0)
        cameraTexCoordinates.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, cameraTexCoordinates)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(texCoordHandle)
        GLES20.glDepthMask(true)
    }

    private fun createProgram(vertex: String, fragment: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragment)
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vs)
            GLES20.glAttachShader(it, fs)
            GLES20.glLinkProgram(it)
            val status = IntArray(1)
            GLES20.glGetProgramiv(it, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) throw IllegalStateException(GLES20.glGetProgramInfoLog(it))
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(shader))
        return shader
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(values)
            position(0)
        }
}
