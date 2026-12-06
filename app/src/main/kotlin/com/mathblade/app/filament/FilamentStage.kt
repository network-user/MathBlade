package com.mathblade.app.filament

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Compose-хост для сцены Filament. Размещается внутри Box.
 *
 * @param controller обновляет сцену каждый кадр до рендера.
 * @param onReady вызывается один раз, когда FilamentEngine создан и Surface готов.
 */
@Composable
fun FilamentStage(
    modifier: Modifier = Modifier,
    controller: SceneController? = null,
    onReady: (FilamentEngine) -> Unit = {}
) {
    // SurfaceView нужен как Context и как владелец SurfaceHolder.
    val surfaceViewState = remember { mutableStateOf<SurfaceView?>(null) }
    // Счётчик готового Surface: увеличивается в surfaceCreated / surfaceChanged.
    val surfaceGeneration = remember { mutableIntStateOf(0) }
    // Движок создаётся один раз и живёт до onDispose.
    val engineState = remember { mutableStateOf<FilamentEngine?>(null) }
    val onReadyRef = remember { mutableStateOf(onReady) }
    onReadyRef.value = onReady

    AndroidView(
        modifier = modifier,
        factory = { context: Context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(createdHolder: SurfaceHolder) {
                        surfaceViewState.value = this@apply
                        surfaceGeneration.intValue++
                    }

                    override fun surfaceChanged(
                        changedHolder: SurfaceHolder,
                        format: Int,
                        width: Int,
                        height: Int
                    ) {
                        surfaceViewState.value = this@apply
                        engineState.value?.let {
                            it.recreateSwapChain(changedHolder.surface)
                            it.setViewport(width, height)
                        }
                        surfaceGeneration.intValue++
                    }

                    override fun surfaceDestroyed(destroyedHolder: SurfaceHolder) {
                        // Не destroy() движок здесь: Surface часто пересоздаётся
                        // при сборке/возврате экрана, сцена должна сохраниться.
                    }
                })
            }
        }
    )

    // Создаём FilamentEngine один раз, когда Surface впервые готов.
    LaunchedEffect(surfaceGeneration.intValue) {
        if (engineState.value != null) return@LaunchedEffect
        val view = surfaceViewState.value ?: return@LaunchedEffect
        val surface = view.holder.surface
        if (!surface.isValid) return@LaunchedEffect

        val created = FilamentEngine(view.context, surface)
        val frame = view.holder.surfaceFrame
        created.setViewport(frame.width(), frame.height())
        engineState.value = created
        created.setController(controller)
        onReadyRef.value(created)
    }

    // Передаём актуальный контроллер без пересоздания движка.
    LaunchedEffect(engineState.value, controller) {
        engineState.value?.setController(controller)
    }

    // Цикл кадров: считаем deltaSeconds и рендерим.
    LaunchedEffect(engineState.value) {
        val current = engineState.value ?: return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last).coerceAtLeast(1L) / 1_000_000_000f
                last = now
                current.renderFrame(dt)
            }
        }
    }

    // Освобождаем движок при уходе с экрана.
    DisposableEffect(Unit) {
        onDispose {
            engineState.value?.destroy()
            engineState.value = null
        }
    }
}
