package com.mathblade.app.filament

import android.content.Context
import android.view.Surface
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import java.nio.ByteBuffer

/** Вызывается каждый кадр до рендера, чтобы анимировать сцену. */
interface SceneController {
    fun update(dt: Float)
}

/** Сборщик сцены, чтобы создание сущностей можно было вынести в отдельный класс. */
fun interface SceneBuilder {
    fun build(engine: FilamentEngine)
}

/**
 * Обёртка над Filament 1.40: владеет Engine, Renderer, Scene, Camera, View и swap chain.
 * Создаётся один раз для Surface и освобождается в destroy().
 */
class FilamentEngine(context: Context, surface: Surface) {
    companion object {
        init {
            System.loadLibrary("filament-jni")
        }
    }

    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val cameraEntity: Int = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val view: View = engine.createView()

    private var swapChain: SwapChain? = null
    private var controller: SceneController? = null
    private var destroyed = false

    // Сущности, добавленные через addEntity; удаляются из сцены в destroy().
    private val ownedEntities = mutableSetOf<Int>()

    // Материалы и light-компоненты, созданные внутри движка.
    private val ownedMaterials = mutableSetOf<Material>()
    private val lightEntities = mutableListOf<Int>()
    private var indirectLight: IndirectLight? = null
    private var colorGrading: ColorGrading? = null

    init {
        @Suppress("UNUSED_VARIABLE")
        val appContext = context.applicationContext

        view.scene = scene
        view.camera = camera

        // Тёмно-синий фон. Filament ожидает линейные RGB.
        val clearOptions = renderer.clearOptions
        clearOptions.clearColor = floatArrayOf(0.02f, 0.04f, 0.09f, 1f)
        clearOptions.clear = true
        renderer.clearOptions = clearOptions

        // Tone mapping ACES и мягкие тени.
        view.toneMapping = View.ToneMapping.ACES
        val grading = ColorGrading.Builder()
            .toneMapping(ColorGrading.ToneMapping.ACES)
            .exposure(1.0f)
            .build(engine)
        colorGrading = grading
        view.colorGrading = grading

        view.setShadowType(View.ShadowType.PCF)
        view.setShadowingEnabled(true)

        setupLights()
        setupAmbientLight()
        setupCamera(1f, 1f)

        recreateSwapChain(surface)
    }

    private fun setupLights() {
        val shadowOptions = LightManager.ShadowOptions().apply {
            mapSize = 1024
            shadowCascades = 1
            constantBias = -0.0001f
            normalBias = 0.02f
        }

        // Направленный свет с тенью.
        val sun = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .direction(0.4f, -1.0f, 0.3f)
            .color(1.0f, 0.94f, 0.84f)
            .intensity(110_000f)
            .castShadows(true)
            .shadowOptions(shadowOptions)
            .build(engine, sun)
        scene.addEntity(sun)
        lightEntities += sun
    }

    private fun setupAmbientLight() {
        // Равномерное окружение без HDRI-ассета: SH 3-го порядка.
        val sh = FloatArray(9 * 3)
        sh[0] = 0.55f
        sh[1] = 0.62f
        sh[2] = 0.78f
        val ibl = IndirectLight.Builder()
            .irradiance(3, sh)
            .intensity(0.7f)
            .build(engine)
        indirectLight = ibl
        scene.indirectLight = ibl
    }

    private fun setupCamera(width: Float, height: Float) {
        val aspect = if (height > 0f) width / height else 1f
        camera.setLensProjection(45.0, aspect.toDouble(), 0.1, 100.0)
        camera.lookAt(0.0, 1.2, 5.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
    }

    /** Пересоздаёт swap chain (при изменении размера или повторном создании Surface). */
    fun recreateSwapChain(surface: Surface) {
        check(!destroyed) { "FilamentEngine уже destroy()" }
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = engine.createSwapChain(surface, SwapChain.CONFIG_DEFAULT)
    }

    /** Устанавливает размер viewport в пикселях Surface и обновляет проекцию камеры. */
    fun setViewport(width: Int, height: Int) {
        if (destroyed) return
        view.viewport = Viewport(0, 0, width, height)
        setupCamera(width.toFloat(), height.toFloat())
    }

    /** Регистрирует объект, обновляющий сцену каждый кадр. */
    fun setController(c: SceneController?) {
        controller = c
    }

    /** Добавляет сущность в сцену и запоминает её для корректной очистки. */
    fun addEntity(entity: Int) {
        if (destroyed) return
        ownedEntities += entity
        scene.addEntity(entity)
    }

    /** Удаляет сущность из сцены. */
    fun removeEntity(entity: Int) {
        if (destroyed) return
        ownedEntities -= entity
        scene.removeEntity(entity)
    }

    /**
     * Загружает скомпилированный filamat. Материал регистрируется во внутреннем списке
     * и будет освобождён в destroy(); явно удалять его обычно не нужно.
     */
    fun loadMaterial(bytes: ByteArray): Material {
        check(!destroyed) { "FilamentEngine уже destroy()" }
        val buffer = ByteBuffer.allocateDirect(bytes.size)
        buffer.put(bytes)
        buffer.flip()
        val material = Material.Builder().payload(buffer, bytes.size).build(engine)
        ownedMaterials += material
        return material
    }

    /** Явно освобождает материал, загруженный через loadMaterial. */
    fun destroyMaterial(material: Material) {
        if (destroyed) return
        if (ownedMaterials.remove(material)) {
            engine.destroyMaterial(material)
        }
    }

    /** Обновляет сцену через контроллер и рендерит один кадр. */
    fun renderFrame(deltaSeconds: Float) {
        if (destroyed) return
        val chain = swapChain ?: return
        controller?.update(deltaSeconds)
        if (renderer.beginFrame(chain, 0L)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    fun scene(): Scene = scene
    fun engine(): Engine = engine
    fun view(): View = view
    fun renderer(): Renderer = renderer
    fun camera(): Camera = camera

    /** Освобождает все ресурсы. Повторный вызов безопасен. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        controller = null

        swapChain?.let {
            engine.destroySwapChain(it)
            swapChain = null
        }

        ownedEntities.forEach { scene.removeEntity(it) }
        ownedEntities.clear()

        lightEntities.forEach { lightEntity ->
            scene.removeEntity(lightEntity)
            engine.lightManager.destroy(lightEntity)
            EntityManager.get().destroy(lightEntity)
        }
        lightEntities.clear()

        colorGrading?.let { engine.destroyColorGrading(it) }
        colorGrading = null
        indirectLight?.let { engine.destroyIndirectLight(it) }
        indirectLight = null

        ownedMaterials.forEach { engine.destroyMaterial(it) }
        ownedMaterials.clear()

        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyRenderer(renderer)
        engine.destroy()
    }
}
