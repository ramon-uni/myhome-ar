package br.com.myhomear

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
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
        // GLSurfaceView creates its internal GLThread when the platform renderer is set.
        // Keep this method distinct from GLSurfaceView.setRenderer to avoid overload confusion.
        renderer = value
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        super.setRenderer(value)
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY)
    }
}

class ArRenderer(
    private val sessionProvider: () -> Session?,
    private val listener: Listener
) : GLSurfaceView.Renderer {
    interface Listener {
        fun onPoseUpdate(xMeters: Float, forwardMeters: Float, headingRadians: Float, tracking: Boolean)
    }

    private var textureId = -1
    private var program = 0
    private var positionHandle = 0
    private var texCoordHandle = 0
    private var textureHandle = 0
    private lateinit var vertices: FloatBuffer
    private lateinit var textureCoordinates: FloatBuffer
    private lateinit var transformedCoordinates: FloatBuffer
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
        val vertexShader = """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            uniform mat4 u_TexCoordTransform;
            void main() {
                gl_Position = a_Position;
                v_TexCoord = (u_TexCoordTransform * vec4(a_TexCoord, 0.0, 1.0)).xy;
            }
        """.trimIndent()
        val fragmentShader = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            varying vec2 v_TexCoord;
            void main() { gl_FragColor = texture2D(sTexture, v_TexCoord); }
        """.trimIndent()
        program = createProgram(vertexShader, fragmentShader)
        positionHandle = GLES20.glGetAttribLocation(program, "a_Position")
        texCoordHandle = GLES20.glGetAttribLocation(program, "a_TexCoord")
        textureHandle = GLES20.glGetUniformLocation(program, "sTexture")
        val vertexData = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val texData = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
        vertices = floatBuffer(vertexData)
        textureCoordinates = floatBuffer(texData)
        transformedCoordinates = floatBuffer(FloatArray(8))
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        sessionProvider()?.setCameraTextureName(textureId)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val session = sessionProvider() ?: return
        try {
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
        } catch (_: com.google.ar.core.exceptions.CameraNotAvailableException) {
            listener.onPoseUpdate(0f, 0f, 0f, false)
        } catch (_: Exception) {
        }
    }

    private fun drawCamera(frame: com.google.ar.core.Frame) {
        val input = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        frame.transformCoordinates2d(
            Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
            input,
            Coordinates2d.TEXTURE_NORMALIZED,
            transformedCoordinates
        )
        vertices.position(0)
        transformedCoordinates.position(0)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(textureHandle, 0)
        val matrixLocation = GLES20.glGetUniformLocation(program, "u_TexCoordTransform")
        val identity = floatArrayOf(1f,0f,0f,0f, 0f,1f,0f,0f, 0f,0f,1f,0f, 0f,0f,0f,1f)
        GLES20.glUniformMatrix4fv(matrixLocation, 1, false, identity, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, transformedCoordinates)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(texCoordHandle)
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
