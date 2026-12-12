package com.example.voxel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

private class SafeHighPrecisionEglConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val candidates = arrayOf(
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_NONE
            )
        )
        val numConfigs = IntArray(1)
        val configs = arrayOfNulls<EGLConfig>(1)
        for (spec in candidates) {
            if (egl.eglChooseConfig(display, spec, configs, 1, numConfigs) &&
                numConfigs[0] > 0 && configs[0] != null
            ) {
                return configs[0]!!
            }
        }
        val anySpec = intArrayOf(EGL10.EGL_NONE)
        if (egl.eglChooseConfig(display, anySpec, configs, 1, numConfigs) &&
            numConfigs[0] > 0 && configs[0] != null
        ) {
            return configs[0]!!
        }
        throw IllegalArgumentException("No EGLConfig available")
    }
}

class FreecivGLSurfaceView(
    context: Context,
    val renderer: FreecivGLRenderer,
    var onTileTapped: ((Int, Int) -> Unit)? = null
) : GLSurfaceView(context) {

    private var prevX = 0f
    private var prevY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var movedTooFar = false
    private var twoFingerPrevX = 0f
    private var twoFingerPrevY = 0f
    private var wasMultiTouch = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.zoomByScale(detector.scaleFactor)
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        holder.setFormat(PixelFormat.RGBA_8888)
        setEGLConfigChooser(SafeHighPrecisionEglConfigChooser())
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (abs(vScroll) > 0.01f) {
                renderer.zoomByScale(1.16f.pow(vScroll))
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        val pointerCount = event.pointerCount

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                prevX = event.x
                prevY = event.y
                downTimeMs = System.currentTimeMillis()
                movedTooFar = false
                wasMultiTouch = false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                wasMultiTouch = true
                movedTooFar = true
                if (pointerCount >= 2) {
                    twoFingerPrevX = (event.getX(0) + event.getX(1)) * 0.5f
                    twoFingerPrevY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (pointerCount >= 2) {
                    wasMultiTouch = true
                    val cx = (event.getX(0) + event.getX(1)) * 0.5f
                    val cy = (event.getY(0) + event.getY(1)) * 0.5f
                    val dx = cx - twoFingerPrevX
                    val dy = cy - twoFingerPrevY
                    twoFingerPrevX = cx
                    twoFingerPrevY = cy
                    if (!scaleDetector.isInProgress || abs(dx) > 2.5f || abs(dy) > 2.5f) {
                        renderer.orbitByDelta(-dx * 0.0045f, -dy * 0.0040f)
                    }
                } else if (!wasMultiTouch) {
                    val dx = event.x - prevX
                    val dy = event.y - prevY
                    prevX = event.x
                    prevY = event.y
                    if (hypot(event.x - downX, event.y - downY) > 18f) {
                        movedTooFar = true
                    }
                    if (movedTooFar) {
                        renderer.panByScreenDelta(dx, dy)
                    }
                }
            }

            MotionEvent.ACTION_UP -> {
                val dt = System.currentTimeMillis() - downTimeMs
                if (!movedTooFar && !wasMultiTouch && dt < 320L) {
                    val picked = renderer.pickTileAtScreen(event.x, event.y)
                    if (picked != null) {
                        onTileTapped?.invoke(picked.first, picked.second)
                    }
                }
            }
        }
        return true
    }
}

data class CameraCommand(
    val id: Long = System.nanoTime(),
    val reset: Boolean = false,
    val focusTile: Pair<Int, Int>? = null,
    val zoomFactor: Float = 1f,
    val mapW: Int = 6,
    val mapH: Int = 6,
    val topologyId: Int = 0,
    val mode: SceneRenderMode = SceneRenderMode.WORLD_MAP
)

@Composable
fun FreecivMapGLView(
    snapshot: VoxelSceneSnapshot,
    cameraCommand: CameraCommand?,
    onTileTapped: (Int, Int) -> Unit,
    onStatsUpdated: (Int, Int) -> Unit = { _, _ -> },
    onCityBillboardsUpdated: (List<ProjectedCityBillboard>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestOnStatsUpdated = rememberUpdatedState(onStatsUpdated)
    val latestOnBillboardsUpdated = rememberUpdatedState(onCityBillboardsUpdated)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val pendingBillboards = remember { AtomicReference<List<ProjectedCityBillboard>>(emptyList()) }
    val billboardPostScheduled = remember { AtomicBoolean(false) }

    val renderer = remember {
        FreecivGLRenderer(
            onStatsUpdated = { tiles, tris -> latestOnStatsUpdated.value(tiles, tris) },
            onCityBillboardsUpdated = { list ->
                pendingBillboards.set(list)
                if (billboardPostScheduled.compareAndSet(false, true)) {
                    mainHandler.post {
                        billboardPostScheduled.set(false)
                        latestOnBillboardsUpdated.value(pendingBillboards.get())
                    }
                }
            }
        )
    }

    LaunchedEffect(snapshot) {
        renderer.submitSnapshot(snapshot)
    }

    LaunchedEffect(cameraCommand?.id) {
        cameraCommand?.let { cmd ->
            if (cmd.reset) {
                renderer.resetIsometricCamera(cmd.mode, cmd.mapW, cmd.mapH, cmd.topologyId)
            } else if (cmd.zoomFactor != 1f) {
                renderer.zoomByScale(cmd.zoomFactor)
            } else if (cmd.focusTile != null) {
                val spacing = if (snapshot.blendNeighbors) 10.0f else 11.4f
                renderer.focusOnWorldTile(
                    cmd.focusTile.first,
                    cmd.focusTile.second,
                    cmd.mapW,
                    cmd.mapH,
                    cmd.topologyId,
                    spacing
                )
            }
        }
    }

    val surfaceRef = remember { arrayOfNulls<FreecivGLSurfaceView>(1) }
    var isGlPaused by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val view = surfaceRef[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isGlPaused) {
                        view.onResume()
                        isGlPaused = false
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isGlPaused) {
                        view.onPause()
                        isGlPaused = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mainHandler.removeCallbacksAndMessages(null)
            if (!isGlPaused) {
                surfaceRef[0]?.onPause()
                isGlPaused = true
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FreecivGLSurfaceView(ctx, renderer, onTileTapped).also {
                surfaceRef[0] = it
                isGlPaused = false
                renderer.submitSnapshot(snapshot)
                renderer.resetIsometricCamera(snapshot.mode, snapshot.mapWidth, snapshot.mapHeight, snapshot.topologyId)
            }
        },
        update = { view ->
            surfaceRef[0] = view
            view.onTileTapped = onTileTapped
        }
    )
}
