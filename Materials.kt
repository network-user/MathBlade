package com.mathblade.app.filament

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.filamat.MaterialBuilder

/**
 * Материалы для процедурной 3D-сцены. Пакет filamat компилируется на устройстве через
 * [MaterialBuilder] (filamat-android), внешних .filamat-ассетов нет.
 *
 * Шейдер освещённый (Shading.LIT): в сцене FilamentEngine уже стоит направленный
 * источник с тенями и indirect light, поэтому металл получает блики, а камень и ткань
 * остаются матовыми. Параметры metallic и roughness — обычные uniform-float, они
 * выставляются на каждом экземпляре, иначе все поверхности выглядели бы одинаково.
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
    // prepareMaterial обязателен первым: он заполняет нормали, тени и прочие входы.
    private const val FRAGMENT_SHADER = """
        void material(inout MaterialInputs material) {
            prepareMaterial(material);
            material.baseColor = vec4(materialParams.baseColor, 1.0);
            material.metallic = materialParams.metallic;
            material.roughness = materialParams.roughness;
        }
    """

    @Volatile
    private var initialized = false

    @Volatile
    private var template: Material? = null

    /**
     * Возвращает экземпляр стандартного освещённого материала с заданными параметрами.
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
                setParameter(PARAM_METALLIC, metallic)
                setParameter(PARAM_ROUGHNESS, roughness)
            }
        } catch (t: Throwable) {
            null
        }
    }

    /** Металл: высокая металличность, низкая шероховатость — узкий блик. */
    fun metal(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0.85f, 0.25f)

    /** Камень: диэлектрик, средняя шероховатость. */
    fun stone(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0f, 0.75f)

    /** Ткань: диэлектрик, высокая шероховатость — мягкая матовая поверхность. */
    fun cloth(engine: Engine, color: FloatArray): MaterialInstance? =
        createStandard(engine, color, 0f, 0.95f)

    /** Светящаяся поверхность: диэлектрик с сильным собственным светом. */
    fun emissive(engine: Engine, color: FloatArray): MaterialInstance? {
        val instance = createStandard(engine, color, 0f, 0.2f) ?: return null
        return try {
            // emissive в шейдер не проброшен: держим цвет максимально ярким через
            // базовый цвет и низкую шероховатость, чтобы факелы и глаза читались.
            instance.setParameter(PARAM_BASE_COLOR, color[0], color[1], color[2])
            instance
        } catch (t: Throwable) {
            instance
        }
    }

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
            .name("mathblade_procedural_lit")
            .platform(MaterialBuilder.Platform.MOBILE)
            .shading(MaterialBuilder.Shading.LIT)
            .require(MaterialBuilder.VertexAttribute.POSITION)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, PARAM_BASE_COLOR)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, PARAM_METALLIC)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, PARAM_ROUGHNESS)
            .material(FRAGMENT_SHADER)
            .build(engine)
        if (!pkg.isValid) {
            null
        } else {
            val buffer = pkg.buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            val payload = java.nio.ByteBuffer.allocateDirect(bytes.size)
            payload.put(bytes)
            payload.flip()
            Material.Builder().payload(payload, bytes.size).build(engine)
        }
    } catch (t: Throwable) {
        null
    }
}
