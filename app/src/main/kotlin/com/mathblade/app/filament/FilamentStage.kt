package com.mathblade.app.filament

import android.content.Context
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val TAG = "FilamentStage"

/**
 * Compose host for a Filament scene. Uses a plain SurfaceView; the render
 * loop runs in a Compose LaunchedEffect so a MonotonicFrameClock is available.
 */
@Composable
fun FilamentStage(
    modifier: Modifier = Modifier,
    controller: SceneController? = null,
    onReady: (FilamentEngine) -> Unit = {}
) {
    var engine by remember { mutableStateOf<FilamentEngine?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    val controllerRef = remember { mutableStateOf(controller) }
    val readyRef = remember { mutableStateOf(onReady) }
    controllerRef.value = controller
    readyRef.value = onReady

    AndroidView(
        modifier = modifier,
        factory = { context: Context ->
            SurfaceView(context).apply {
                this.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(created: SurfaceHolder) {
                        val surface = created.surface
                        if (!surface.isValid) return
                        if (engine == null) {
                            Log.i(TAG, "creating Filament engine")
                            val createdEngine = FilamentEngine(context, surface)
                            val frame = created.surfaceFrame
                            createdEngine.setViewport(frame.width(), frame.height())
                            controllerRef.value?.let { createdEngine.setController(it) }
                            readyRef.value(createdEngine)
                            engine = createdEngine
                        } else {
                            engine?.recreateSwapChain(surface)
                        }
                        generation++
                    }

                    override fun surfaceChanged(
                        changed: SurfaceHolder,
                        format: Int,
                        width: Int,
                        height: Int
                    ) {
                        engine?.let {
                            it.recreateSwapChain(changed.surface)
                            it.setViewport(width, height)
                        }
                        generation++
                    }

                    override fun surfaceDestroyed(destroyed: SurfaceHolder) {
                        // Engine survives surface recreation.
                    }
                })
            }
        }
    )

    LaunchedEffect(controller) {
        controllerRef.value = controller
        engine?.setController(controller)
    }

    // Render loop with Compose frame clock. Keyed by engine identity + generation.
    LaunchedEffect(engine, generation) {
        val current = engine ?: return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last).coerceAtLeast(1L) / 1_000_000_000f
                last = now
                current.renderFrame(dt)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine?.destroy()
            engine = null
        }
    }
}
