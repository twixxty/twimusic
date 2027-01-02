/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.canvas

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Single-video OpenGL ES 2.0 compositor for Portrait Bleed canvases.
 * ExoPlayer decodes directly into an external OES [SurfaceTexture]; every frame is stitched into
 * `(top canvas + reflected bottom-18% bleed)` and passed through a 4-level separable Gaussian
 * pyramid on the GPU so the canvas itself softens seamlessly into full-opacity bleed at 60fps
 * with zero secondary video/bitmap layers or frame-sync haze.
 */
internal class CanvasBleedGlRenderer(
    private val onVideoSurfaceReady: (Surface) -> Unit,
    private val onVideoSurfaceDestroyed: (Surface) -> Unit,
    private val onSurfaceLost: () -> Unit = {},
) : TextureView.SurfaceTextureListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null

    private var viewWidth = 0
    private var viewHeight = 0

    @Volatile private var videoAspect = 1f
    @Volatile private var seamFraction = 0.60f
    @Volatile private var blurStartFraction = 0.68f
    @Volatile private var toneStartFraction = 0.90f
    @Volatile private var grainAlpha = 0.0117f
    @Volatile private var horizontalBleed = false

    private var videoTexId = 0
    private var videoSurfaceTexture: SurfaceTexture? = null
    private var videoSurface: Surface? = null
    private val texMatrix = FloatArray(16).apply { android.opengl.Matrix.setIdentityM(this, 0) }
    @Volatile private var hasFrame = false
    @Volatile private var released = false

    private var stitchProgram = 0
    private var blurProgram = 0
    private var screenProgram = 0

    private var stitchVideoTexLoc = -1
    private var stitchTexMatrixLoc = -1
    private var stitchVideoAspectLoc = -1
    private var stitchViewAspectLoc = -1
    private var stitchSeamLoc = -1
    private var stitchHorizontalLoc = -1
    private var stitchPosLoc = -1
    private var stitchUvLoc = -1

    private var blurTexLoc = -1
    private var blurStepLoc = -1
    private var blurPosLoc = -1
    private var blurUvLoc = -1

    private var screenVideoTexLoc = -1
    private val screenBlurLocs = IntArray(4) { -1 }
    private var screenTexMatrixLoc = -1
    private var screenVideoAspectLoc = -1
    private var screenViewAspectLoc = -1
    private var screenSeamLoc = -1
    private var screenBlurStartLoc = -1
    private var screenToneStartLoc = -1
    private var screenGrainAlphaLoc = -1
    private var screenHorizontalLoc = -1
    private var screenPosLoc = -1
    private var screenUvLoc = -1

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    private class FboTarget(
        var fbo: Int = 0,
        var tex: Int = 0,
        var width: Int = 0,
        var height: Int = 0,
    )

    private val baseFbo = FboTarget()
    private val blurFbos = Array(4) { FboTarget() }
    private val blurTmpFbos = Array(4) { FboTarget() }

    fun updateParams(
        videoAspectRatio: Float,
        seam: Float,
        blurStart: Float,
        toneStart: Float,
        grain: Float = 0.0117f,
        horizontal: Boolean = false,
    ) {
        val safeAspect = videoAspectRatio.coerceIn(0.2f, 4f)
        val safeSeam = seam.coerceIn(0.30f, 1f)
        val safeBlurStart = blurStart.coerceIn(0.40f, 1f)
        val safeToneStart = toneStart.coerceIn(0.60f, 1.5f)
        val changed =
            kotlin.math.abs(videoAspect - safeAspect) > 0.002f ||
                kotlin.math.abs(seamFraction - safeSeam) > 0.002f ||
                kotlin.math.abs(blurStartFraction - safeBlurStart) > 0.002f ||
                kotlin.math.abs(toneStartFraction - safeToneStart) > 0.002f ||
                kotlin.math.abs(grainAlpha - grain) > 0.0005f ||
                horizontalBleed != horizontal
        videoAspect = safeAspect
        seamFraction = safeSeam
        blurStartFraction = safeBlurStart
        toneStartFraction = safeToneStart
        grainAlpha = grain
        horizontalBleed = horizontal
        if (changed && hasFrame && !released) {
            glHandler?.post {
                if (!released && hasFrame) drawCurrentFrame(updateTexImage = false)
            }
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        released = false
        val thread = HandlerThread("CanvasBleedGL").apply { start() }
        val handler = Handler(thread.looper)
        glThread = thread
        glHandler = handler
        handler.post {
            initGl(surface, width, height)
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        glHandler?.post {
            if (!released) {
                viewWidth = width.coerceAtLeast(1)
                viewHeight = height.coerceAtLeast(1)
                if (seamFraction < 0.995f) allocatePyramid(viewWidth, viewHeight)
                if (hasFrame) drawCurrentFrame(updateTexImage = false)
            }
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val targetVideoSurface = videoSurface
        if (targetVideoSurface != null) {
            onVideoSurfaceDestroyed(targetVideoSurface)
        }
        released = true
        val handler = glHandler
        val thread = glThread
        glHandler = null
        glThread = null
        if (handler != null) {
            val latch = CountDownLatch(1)
            handler.post {
                releaseGl()
                latch.countDown()
            }
            runCatching { latch.await(400L, TimeUnit.MILLISECONDS) }
        }
        thread?.quitSafely()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun initGl(displaySurface: SurfaceTexture, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)

        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
            return
        }
        eglConfig = configs[0]
        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        eglSurface = EGL14.eglCreateWindowSurface(
            eglDisplay,
            eglConfig,
            displaySurface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            notifySurfaceLost()
            return
        }

        stitchProgram = buildProgram(QUAD_VERT_SHADER, STITCH_FRAG_SHADER)
        blurProgram = buildProgram(QUAD_VERT_SHADER, BLUR_FRAG_SHADER)
        screenProgram = buildProgram(QUAD_VERT_SHADER, SCREEN_FRAG_SHADER)
        if (stitchProgram == 0 || blurProgram == 0 || screenProgram == 0) {
            notifySurfaceLost()
            return
        }

        stitchVideoTexLoc = GLES20.glGetUniformLocation(stitchProgram, "uVideoTex")
        stitchTexMatrixLoc = GLES20.glGetUniformLocation(stitchProgram, "uTexMatrix")
        stitchVideoAspectLoc = GLES20.glGetUniformLocation(stitchProgram, "uVideoAspect")
        stitchViewAspectLoc = GLES20.glGetUniformLocation(stitchProgram, "uViewAspect")
        stitchSeamLoc = GLES20.glGetUniformLocation(stitchProgram, "uSeam")
        stitchHorizontalLoc = GLES20.glGetUniformLocation(stitchProgram, "uHorizontal")
        stitchPosLoc = GLES20.glGetAttribLocation(stitchProgram, "aPos")
        stitchUvLoc = GLES20.glGetAttribLocation(stitchProgram, "aUv")

        blurTexLoc = GLES20.glGetUniformLocation(blurProgram, "uTex")
        blurStepLoc = GLES20.glGetUniformLocation(blurProgram, "uStep")
        blurPosLoc = GLES20.glGetAttribLocation(blurProgram, "aPos")
        blurUvLoc = GLES20.glGetAttribLocation(blurProgram, "aUv")

        screenVideoTexLoc = GLES20.glGetUniformLocation(screenProgram, "uVideoTex")
        for (level in 0 until 4) {
            screenBlurLocs[level] = GLES20.glGetUniformLocation(screenProgram, "uBlur$level")
        }
        screenTexMatrixLoc = GLES20.glGetUniformLocation(screenProgram, "uTexMatrix")
        screenVideoAspectLoc = GLES20.glGetUniformLocation(screenProgram, "uVideoAspect")
        screenViewAspectLoc = GLES20.glGetUniformLocation(screenProgram, "uViewAspect")
        screenSeamLoc = GLES20.glGetUniformLocation(screenProgram, "uSeam")
        screenBlurStartLoc = GLES20.glGetUniformLocation(screenProgram, "uBlurStart")
        screenToneStartLoc = GLES20.glGetUniformLocation(screenProgram, "uToneStart")
        screenGrainAlphaLoc = GLES20.glGetUniformLocation(screenProgram, "uGrainAlpha")
        screenHorizontalLoc = GLES20.glGetUniformLocation(screenProgram, "uHorizontal")
        screenPosLoc = GLES20.glGetAttribLocation(screenProgram, "aPos")
        screenUvLoc = GLES20.glGetAttribLocation(screenProgram, "aUv")

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        videoTexId = texIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTexId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        hasFrame = false
        val st = SurfaceTexture(videoTexId)
        st.setOnFrameAvailableListener({
            if (!released) drawCurrentFrame(updateTexImage = true)
        }, glHandler)
        val surf = Surface(st)
        videoSurfaceTexture = st
        videoSurface = surf

        if (seamFraction < 0.995f) {
            allocatePyramid(viewWidth, viewHeight)
        }

        mainHandler.post {
            if (!released && videoSurface === surf) {
                onVideoSurfaceReady(surf)
            }
        }
    }

    private fun allocatePyramid(vw: Int, vh: Int) {
        val isWide = vw > vh
        val w0 = if (isWide) (vw / 3).coerceIn(320, 900) else (vw / 3).coerceIn(180, 420)
        val h0 = if (isWide) (vh / 3).coerceIn(180, 420) else (vh / 3).coerceIn(320, 900)
        val minW = if (isWide) 72 else 36
        val minH = if (isWide) 36 else 72
        ensureFbo(baseFbo, w0, h0)
        for (level in 0 until 4) {
            val div = 1 shl level
            val lw = (w0 / div).coerceAtLeast(minW)
            val lh = (h0 / div).coerceAtLeast(minH)
            ensureFbo(blurFbos[level], lw, lh)
            ensureFbo(blurTmpFbos[level], lw, lh)
        }
    }

    private fun ensureFbo(target: FboTarget, width: Int, height: Int) {
        if (target.fbo != 0 && target.width == width && target.height == height) return
        deleteFbo(target)
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, texs, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texs[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            texs[0],
            0
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        target.fbo = fbos[0]
        target.tex = texs[0]
        target.width = width
        target.height = height
    }

    private fun drawCurrentFrame(updateTexImage: Boolean) {
        if (eglDisplay === EGL14.EGL_NO_DISPLAY || eglSurface === EGL14.EGL_NO_SURFACE || released) return
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return
        val st = videoSurfaceTexture ?: return
        if (updateTexImage) {
            val updated = runCatching {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
            }.isSuccess
            if (updated) hasFrame = true
        }
        if (!hasFrame) return

        val vw = viewWidth.coerceAtLeast(1)
        val vh = viewHeight.coerceAtLeast(1)
        val viewAspect = vw.toFloat() / vh.toFloat()
        val seam = seamFraction
        val bleedActive = seam < 0.995f
        val horizontal = if (horizontalBleed) 1f else 0f

        if (bleedActive) {
            if (baseFbo.fbo == 0) allocatePyramid(vw, vh)
            // 1. Stitch OES video (0..seam) + reflected 18% bleed strip (seam..1.0) into baseFbo.
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, baseFbo.fbo)
            GLES20.glViewport(0, 0, baseFbo.width, baseFbo.height)
            GLES20.glUseProgram(stitchProgram)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTexId)
            GLES20.glUniform1i(stitchVideoTexLoc, 0)
            GLES20.glUniformMatrix4fv(stitchTexMatrixLoc, 1, false, texMatrix, 0)
            GLES20.glUniform1f(stitchVideoAspectLoc, videoAspect)
            GLES20.glUniform1f(stitchViewAspectLoc, viewAspect)
            GLES20.glUniform1f(stitchSeamLoc, seam)
            GLES20.glUniform1f(stitchHorizontalLoc, horizontal)
            drawQuad(stitchPosLoc, stitchUvLoc)

            // 2. Multi-pass separable 9-tap (5-fetch bilinear) Gaussian pyramid (~14px -> 38px -> 115px -> 225px equiv).
            var srcTex = baseFbo.tex
            val strides = floatArrayOf(1.3f, 2.0f, 2.4f, 2.8f)
            val passes = intArrayOf(1, 2, 2, 3)
            GLES20.glUseProgram(blurProgram)
            for (level in 0 until 4) {
                val dst = blurFbos[level]
                val tmp = blurTmpFbos[level]
                val stride = strides[level]
                var passSrc = srcTex
                repeat(passes[level]) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, tmp.fbo)
                    GLES20.glViewport(0, 0, tmp.width, tmp.height)
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, passSrc)
                    GLES20.glUniform1i(blurTexLoc, 0)
                    GLES20.glUniform2f(blurStepLoc, stride / dst.width.toFloat(), 0f)
                    drawQuad(blurPosLoc, blurUvLoc)

                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, dst.fbo)
                    GLES20.glViewport(0, 0, dst.width, dst.height)
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tmp.tex)
                    GLES20.glUniform1i(blurTexLoc, 0)
                    GLES20.glUniform2f(blurStepLoc, 0f, stride / dst.height.toFloat())
                    drawQuad(blurPosLoc, blurUvLoc)

                    passSrc = dst.tex
                }
                srcTex = dst.tex
            }
        }

        // 3. Final screen pass into TextureView.
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, vw, vh)
        GLES20.glUseProgram(screenProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTexId)
        GLES20.glUniform1i(screenVideoTexLoc, 0)

        for (level in 0 until 4) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1 + level)
            val tex = if (bleedActive) blurFbos[level].tex else 0
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glUniform1i(screenBlurLocs[level], 1 + level)
        }

        GLES20.glUniformMatrix4fv(screenTexMatrixLoc, 1, false, texMatrix, 0)
        GLES20.glUniform1f(screenVideoAspectLoc, videoAspect)
        GLES20.glUniform1f(screenViewAspectLoc, viewAspect)
        GLES20.glUniform1f(screenSeamLoc, seam)
        GLES20.glUniform1f(screenBlurStartLoc, blurStartFraction)
        GLES20.glUniform1f(screenToneStartLoc, toneStartFraction)
        GLES20.glUniform1f(screenGrainAlphaLoc, grainAlpha)
        GLES20.glUniform1f(screenHorizontalLoc, horizontal)
        drawQuad(screenPosLoc, screenUvLoc)

        if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
            hasFrame = false
            notifySurfaceLost()
        }
    }

    private fun notifySurfaceLost() {
        if (released) return
        released = true
        mainHandler.post { onSurfaceLost() }
    }

    private fun drawQuad(posLoc: Int, uvLoc: Int) {
        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        vertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
    }

    private fun deleteFbo(target: FboTarget) {
        if (target.fbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(target.fbo), 0)
            target.fbo = 0
        }
        if (target.tex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(target.tex), 0)
            target.tex = 0
        }
        target.width = 0
        target.height = 0
    }

    private fun releaseGl() {
        hasFrame = false
        runCatching { videoSurface?.release() }
        videoSurface = null
        runCatching { videoSurfaceTexture?.setOnFrameAvailableListener(null) }
        runCatching { videoSurfaceTexture?.release() }
        videoSurfaceTexture = null

        if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
            runCatching { EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext) }
            deleteFbo(baseFbo)
            blurFbos.forEach(::deleteFbo)
            blurTmpFbos.forEach(::deleteFbo)
            if (videoTexId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(videoTexId), 0)
                videoTexId = 0
            }
            if (stitchProgram != 0) {
                GLES20.glDeleteProgram(stitchProgram)
                stitchProgram = 0
            }
            if (blurProgram != 0) {
                GLES20.glDeleteProgram(blurProgram)
                blurProgram = 0
            }
            if (screenProgram != 0) {
                GLES20.glDeleteProgram(screenProgram)
                screenProgram = 0
            }
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }

    private fun buildProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        if (v == 0 || f == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, v)
        GLES20.glAttachShader(prog, f)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        val status = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(id)
            return 0
        }
        return id
    }

    private companion object {
        val QUAD_VERTICES = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f,
        )

        const val QUAD_VERT_SHADER = """
attribute vec2 aPos;
attribute vec2 aUv;
varying vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        const val STITCH_FRAG_SHADER = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vUv;
uniform samplerExternalOES uVideoTex;
uniform mat4 uTexMatrix;
uniform float uVideoAspect;
uniform float uViewAspect;
uniform float uSeam;
uniform float uHorizontal;

void main() {
    vec2 cropUv;
    if (uHorizontal > 0.5) {
        float localX;
        if (vUv.x <= uSeam) {
            localX = vUv.x / max(uSeam, 0.001);
        } else {
            float rt = (vUv.x - uSeam) / max(1.0 - uSeam, 0.001);
            localX = 1.0 - 0.18 * clamp(rt, 0.0, 1.0);
        }
        float boxAspect = uViewAspect * max(uSeam, 0.001);
        float sx = min(1.0, boxAspect / max(uVideoAspect, 0.001));
        float sy = min(1.0, uVideoAspect / max(boxAspect, 0.001));
        cropUv = vec2(
            0.5 + (localX - 0.5) * sx,
            0.5 + (vUv.y - 0.5) * sy
        );
    } else {
        float topY = 1.0 - vUv.y;
        float localTopY;
        if (topY <= uSeam) {
            localTopY = topY / max(uSeam, 0.001);
        } else {
            float rt = (topY - uSeam) / max(1.0 - uSeam, 0.001);
            localTopY = 1.0 - 0.18 * clamp(rt, 0.0, 1.0);
        }
        float boxAspect = uViewAspect / max(uSeam, 0.001);
        float sx = min(1.0, boxAspect / max(uVideoAspect, 0.001));
        float sy = min(1.0, uVideoAspect / max(boxAspect, 0.001));
        cropUv = vec2(
            0.5 + (vUv.x - 0.5) * sx,
            0.5 + ((1.0 - localTopY) - 0.5) * sy
        );
    }
    vec2 mapped = (uTexMatrix * vec4(cropUv, 0.0, 1.0)).xy;
    gl_FragColor = vec4(texture2D(uVideoTex, mapped).rgb, 1.0);
}
"""

        const val BLUR_FRAG_SHADER = """
precision mediump float;
varying vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uStep;

void main() {
    vec3 c = texture2D(uTex, vUv).rgb * 0.22702702;
    vec2 o1 = uStep * 1.38461538;
    vec2 o2 = uStep * 3.23076923;
    c += (texture2D(uTex, clamp(vUv + o1, 0.0, 1.0)).rgb +
          texture2D(uTex, clamp(vUv - o1, 0.0, 1.0)).rgb) * 0.31621622;
    c += (texture2D(uTex, clamp(vUv + o2, 0.0, 1.0)).rgb +
          texture2D(uTex, clamp(vUv - o2, 0.0, 1.0)).rgb) * 0.07027027;
    gl_FragColor = vec4(c, 1.0);
}
"""

        const val SCREEN_FRAG_SHADER = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vUv;
uniform samplerExternalOES uVideoTex;
uniform sampler2D uBlur0;
uniform sampler2D uBlur1;
uniform sampler2D uBlur2;
uniform sampler2D uBlur3;
uniform mat4 uTexMatrix;
uniform float uVideoAspect;
uniform float uViewAspect;
uniform float uSeam;
uniform float uBlurStart;
uniform float uToneStart;
uniform float uGrainAlpha;
uniform float uHorizontal;

vec3 rgbToHsl(vec3 c) {
    float hi = max(max(c.r, c.g), c.b);
    float lo = min(min(c.r, c.g), c.b);
    float d = hi - lo;
    float l = 0.5 * (hi + lo);
    float s = d == 0.0 ? 0.0 : d / max(1.0 - abs(2.0 * l - 1.0), 0.0001);
    float h = 0.0;
    if (d > 0.0) {
        if (hi == c.r) h = mod((c.g - c.b) / d + 6.0, 6.0);
        else if (hi == c.g) h = (c.b - c.r) / d + 2.0;
        else h = (c.r - c.g) / d + 4.0;
        h /= 6.0;
    }
    return vec3(h, s, l);
}

float hueToRgb(float p, float q, float t) {
    float tt = mod(t + 1.0, 1.0);
    if (tt < 1.0 / 6.0) return p + (q - p) * 6.0 * tt;
    if (tt < 0.5) return q;
    if (tt < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - tt) * 6.0;
    return p;
}

vec3 hslToRgb(vec3 hsl) {
    if (hsl.y <= 0.0001) return vec3(hsl.z);
    float q = hsl.z < 0.5 ? hsl.z * (1.0 + hsl.y) : hsl.z + hsl.y - hsl.z * hsl.y;
    float p = 2.0 * hsl.z - q;
    return vec3(
        hueToRgb(p, q, hsl.x + 1.0 / 3.0),
        hueToRgb(p, q, hsl.x),
        hueToRgb(p, q, hsl.x - 1.0 / 3.0)
    );
}

vec3 extractBleedTone() {
    vec2 p0 = uHorizontal > 0.5 ? vec2(0.48 * uSeam, 0.28) : vec2(0.28, 0.72);
    vec2 p1 = uHorizontal > 0.5 ? vec2(0.48 * uSeam, 0.72) : vec2(0.72, 0.72);
    vec2 p2 = uHorizontal > 0.5 ? vec2(0.78 * uSeam, 0.32) : vec2(0.32, 0.54);
    vec2 p3 = uHorizontal > 0.5 ? vec2(0.78 * uSeam, 0.68) : vec2(0.68, 0.54);
    vec3 s0 = texture2D(uBlur3, p0).rgb;
    vec3 s1 = texture2D(uBlur3, p1).rgb;
    vec3 s2 = texture2D(uBlur3, p2).rgb;
    vec3 s3 = texture2D(uBlur3, p3).rgb;
    vec3 lumW = vec3(0.299, 0.587, 0.114);
    float w0 = 1.0 - abs(dot(s0, lumW) - 0.28);
    float w1 = 1.0 - abs(dot(s1, lumW) - 0.28);
    float w2 = 1.0 - abs(dot(s2, lumW) - 0.28);
    float w3 = 1.0 - abs(dot(s3, lumW) - 0.28);
    w0 = max(w0, 0.15); w1 = max(w1, 0.15); w2 = max(w2, 0.15); w3 = max(w3, 0.15);
    vec3 avg = (s0 * w0 + s1 * w1 + s2 * w2 + s3 * w3) / (w0 + w1 + w2 + w3);
    vec3 hsl = rgbToHsl(avg);
    hsl.y = min(hsl.y, 0.50);
    hsl.z = clamp(hsl.z * 1.10, 0.05, 0.22);
    return hslToRgb(hsl);
}

void main() {
    if (uSeam >= 0.995) {
        float sx = min(1.0, uViewAspect / max(uVideoAspect, 0.001));
        float sy = min(1.0, uVideoAspect / max(uViewAspect, 0.001));
        vec2 cropUv = vec2(0.5 + (vUv.x - 0.5) * sx, 0.5 + (vUv.y - 0.5) * sy);
        vec2 mapped = (uTexMatrix * vec4(cropUv, 0.0, 1.0)).xy;
        gl_FragColor = vec4(texture2D(uVideoTex, mapped).rgb, 1.0);
        return;
    }

    float axisPos = uHorizontal > 0.5 ? vUv.x : (1.0 - vUv.y);
    float normArt = axisPos / max(uSeam, 0.001);
    float maxNorm = 1.0 / max(uSeam, 0.001);
    float blurSpan = min(0.85, max(0.32, maxNorm - uBlurStart));
    float u = clamp((normArt - uBlurStart) / blurSpan, 0.0, 1.0);
    float b = pow(u, 1.8);

    vec3 rgb;
    if (b < 0.08) {
        vec2 cropUv;
        if (uHorizontal > 0.5) {
            float boxAspect = uViewAspect * max(uSeam, 0.001);
            float sx = min(1.0, boxAspect / max(uVideoAspect, 0.001));
            float sy = min(1.0, uVideoAspect / max(boxAspect, 0.001));
            float localX = axisPos / max(uSeam, 0.001);
            cropUv = vec2(
                0.5 + (localX - 0.5) * sx,
                0.5 + (vUv.y - 0.5) * sy
            );
        } else {
            float boxAspect = uViewAspect / max(uSeam, 0.001);
            float sx = min(1.0, boxAspect / max(uVideoAspect, 0.001));
            float sy = min(1.0, uVideoAspect / max(boxAspect, 0.001));
            float localTopY = axisPos / max(uSeam, 0.001);
            cropUv = vec2(
                0.5 + (vUv.x - 0.5) * sx,
                0.5 + ((1.0 - localTopY) - 0.5) * sy
            );
        }
        vec2 mapped = (uTexMatrix * vec4(cropUv, 0.0, 1.0)).xy;
        vec3 sharp = texture2D(uVideoTex, mapped).rgb;
        if (b <= 0.0001) {
            rgb = sharp;
        } else {
            vec3 b0 = texture2D(uBlur0, vUv).rgb;
            rgb = mix(sharp, b0, b / 0.08);
        }
    } else if (b < 0.22) {
        vec3 b0 = texture2D(uBlur0, vUv).rgb;
        vec3 b1 = texture2D(uBlur1, vUv).rgb;
        rgb = mix(b0, b1, (b - 0.08) / 0.14);
    } else if (b < 0.52) {
        vec3 b1 = texture2D(uBlur1, vUv).rgb;
        vec3 b2 = texture2D(uBlur2, vUv).rgb;
        rgb = mix(b1, b2, (b - 0.22) / 0.30);
    } else {
        vec3 b2 = texture2D(uBlur2, vUv).rgb;
        vec3 b3 = texture2D(uBlur3, vUv).rgb;
        rgb = mix(b2, b3, clamp((b - 0.52) / 0.48, 0.0, 1.0));
    }

    if (normArt > uToneStart) {
        float toneSpan = min(0.95, max(0.28, maxNorm - uToneStart));
        float tu = clamp((normArt - uToneStart) / toneSpan, 0.0, 1.0);
        float ts = tu * tu * tu * (tu * (tu * 6.0 - 15.0) + 10.0);
        vec3 tone = extractBleedTone();
        rgb = mix(rgb, tone, 0.90 * ts);
    }

    if (normArt > uBlurStart && uGrainAlpha > 0.0) {
        float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
        rgb += (n * 2.0 - 1.0) * uGrainAlpha;
    }

    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
}
"""
    }
}
