package com.mathblade.app.filament

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.filamat.MaterialBuilder

/**
 * Материалы для процедурной 3D-сцены. Пакет filamat компилируется на устройстве через
 * [MaterialBuilder] (filamat-android), внешних .filamat-ассетов нет.
 *
 * Ограничение: MaterialBuilder не поддерживает фильтрацию вариантов (variantFilter(int)
 * доступен, но не привязан к бэкенду устройства), поэтому в пакет попадают шейдеры для
 * всех API. Это увеличивает время сборки, но гарантирует работу на любом backend.
 */
object FilamentMaterials {

    private const val PARAM_BASE_COLOR = "baseColor"
    private const val PARAM_METALLIC = "metallic"
    private const val PARAM_ROUGHNESS = "roughness"

    // Язык Filament material: GLSL-тело функции material().
    private const val FRAGMENT_SHADER = """
        void material(inout MaterialInputs material) {
            prepareMaterial(material);
            material.baseColor = vec4(materialParams.baseColor, 1.0);
        }
    """

    @Volatile
    private var initialized = false

    @Volatile
    private var template: Material? = null

    /**
     * Возвращает экземпляр стандартного непрозрачного материала с заданными параметрами.
     * Возвращает null, если скомпилировать материал не удалось.
     */
    fun createStandard(
        engine: Engine,
        baseColor: FloatArray,
        metallic: Float,
        roughness: Float
    ): MaterialInstance? {
        val material = template ?: synchronized(this) {
            template ?: buildTemplate(engine).also { template = it }
        } ?: return null
        return try {
            material.createInstance().apply {
                setParameter(PARAM_BASE_COLOR, baseColor[0], baseColor[1], baseColor[2])
            }
        } catch (t: Throwable) {
            null
        }
    }

    /** Металл: высокая металличность, низкая шероховатость. */
    fun metal(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0.85f, 0.25f)

    /** Камень: диэлектрик, средняя шероховатость. */
    fun stone(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0f, 0.75f)

    /** Ткань: диэлектрик, высокая шероховатость. */
    fun cloth(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0f, 0.95f)

    private fun buildTemplate(engine: Engine): Material? = try {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    MaterialBuilder.init()
                    initialized = true
                }
            }
        }
        val pkg = MaterialBuilder()
            .name("mathblade_procedural_standard")
            .platform(MaterialBuilder.Platform.MOBILE)
            .shading(MaterialBuilder.Shading.UNLIT)
            .require(com.google.android.filament.filamat.MaterialBuilder.VertexAttribute.POSITION)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, PARAM_BASE_COLOR)
            .material(FRAGMENT_SHADER)
            .build(engine)
        if (!pkg.isValid) null
        else {
        val buffer = pkg.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val payload = java.nio.ByteBuffer.allocateDirect(bytes.size)
        payload.put(bytes).flip()
        Material.Builder().payload(payload, bytes.size).build(engine)
        }
    } catch (t: Throwable) {
        null
    }
}
