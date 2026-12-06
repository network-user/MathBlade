package com.mathblade.app.filament

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.TransformManager
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Поза героя, используемая для анимации атаки и получения урона. */
enum class Pose3D {
    IDLE,
    ATTACK,
    HURT,
    BLOCK
}

/**
 * Геометрия, общая для всех процедурных моделей. Меши генерируются программно и кешируются:
 * одинаковые примитивы переиспользуются разными сущностями.
 */
internal class MeshLibrary(private val engine: Engine) {
    private val cache = HashMap<String, Pair<VertexBuffer, IndexBuffer>>()

    fun box(): Pair<VertexBuffer, IndexBuffer> = cached("box") { createBox() }

    fun sphere(segments: Int = 16, rings: Int = 12): Pair<VertexBuffer, IndexBuffer> =
        cached("sphere_${segments}_${rings}") { createSphere(segments, rings) }

    fun cylinder(sides: Int = 12, capped: Boolean = true): Pair<VertexBuffer, IndexBuffer> =
        cached("cyl_${sides}_$capped") { createCylinder(sides, capped) }

    fun cone(sides: Int = 12): Pair<VertexBuffer, IndexBuffer> =
        cached("cone_$sides") { createCone(sides) }

    private fun cached(key: String, factory: () -> Pair<VertexBuffer, IndexBuffer>) =
        cache.getOrPut(key, factory)

    private fun createBox(): Pair<VertexBuffer, IndexBuffer> {
        // 6 граней по 4 вершины: у каждой грани свои нормали.
        val p = mutableListOf<Float>()
        val n = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        val faces = arrayOf(
            floatArrayOf(0f, 0f, 1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f, 1f, -1f, 1f, 1f),
            floatArrayOf(0f, 0f, -1f, 1f, -1f, -1f, -1f, -1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f),
            floatArrayOf(1f, 0f, 0f, 1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f),
            floatArrayOf(-1f, 0f, 0f, -1f, -1f, -1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f, -1f),
            floatArrayOf(0f, 1f, 0f, -1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, -1f, -1f, 1f, -1f),
            floatArrayOf(0f, -1f, 0f, -1f, -1f, -1f, 1f, -1f, -1f, 1f, -1f, 1f, -1f, -1f, 1f)
        )
        faces.forEach { f ->
            val nx = f[0]; val ny = f[1]; val nz = f[2]
            for (i in 3..14 step 3) {
                p.add(f[i]); p.add(f[i + 1]); p.add(f[i + 2])
                n.add(nx); n.add(ny); n.add(nz)
            }
            val base = p.size / 3 - 4
            idx.add(base); idx.add(base + 1); idx.add(base + 2)
            idx.add(base); idx.add(base + 2); idx.add(base + 3)
        }
        return upload(p, n, idx)
    }

    private fun createSphere(segments: Int, rings: Int): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val n = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        for (y in 0..rings) {
            val phi = (y.toFloat() / rings) * PI.toFloat()
            val sy = cos(phi)
            val r = sin(phi)
            for (x in 0..segments) {
                val theta = (x.toFloat() / segments) * 2f * PI.toFloat()
                val nx = r * cos(theta)
                val nz = r * sin(theta)
                p.add(nx); p.add(sy); p.add(nz)
                n.add(nx); n.add(sy); n.add(nz)
            }
        }
        for (y in 0 until rings) {
            for (x in 0 until segments) {
                val a = y * (segments + 1) + x
                val b = a + segments + 1
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
        return upload(p, n, idx)
    }

    private fun createCylinder(sides: Int, capped: Boolean): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val n = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            val nx = cos(a); val nz = sin(a)
            p.add(nx); p.add(-0.5f); p.add(nz)
            n.add(nx); n.add(0f); n.add(nz)
            p.add(nx); p.add(0.5f); p.add(nz)
            n.add(nx); n.add(0f); n.add(nz)
        }
        for (x in 0 until sides) {
            val a = x * 2
            idx.add(a); idx.add(a + 2); idx.add(a + 1)
            idx.add(a + 1); idx.add(a + 2); idx.add(a + 3)
        }
        if (capped) {
            for (top in booleanArrayOf(false, true)) {
                val y = if (top) 0.5f else -0.5f
                val ny = if (top) 1f else -1f
                val center = p.size / 3
                p.add(0f); p.add(y); p.add(0f)
                n.add(0f); n.add(ny); n.add(0f)
                for (x in 0..sides) {
                    val a = x.toFloat() / sides * 2f * PI.toFloat()
                    p.add(cos(a)); p.add(y); p.add(sin(a))
                    n.add(0f); n.add(ny); n.add(0f)
                }
                for (x in 0 until sides) {
                    if (top) {
                        idx.add(center); idx.add(center + 1 + x); idx.add(center + 2 + x)
                    } else {
                        idx.add(center); idx.add(center + 2 + x); idx.add(center + 1 + x)
                    }
                }
            }
        }
        return upload(p, n, idx)
    }

    private fun createCone(sides: Int): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val n = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        p.add(0f); p.add(0.5f); p.add(0f) // вершина
        n.add(0f); n.add(1f); n.add(0f)
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            val cx = cos(a); val cz = sin(a)
            p.add(cx); p.add(-0.5f); p.add(cz)
            val len = sqrt(cx * cx + 0.25f + cz * cz)
            n.add(cx / len); n.add(0.5f / len); n.add(cz / len)
        }
        for (x in 0 until sides) {
            idx.add(0); idx.add(x + 2); idx.add(x + 1)
        }
        val center = p.size / 3
        p.add(0f); p.add(-0.5f); p.add(0f)
        n.add(0f); n.add(-1f); n.add(0f)
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            p.add(cos(a)); p.add(-0.5f); p.add(sin(a))
            n.add(0f); n.add(-1f); n.add(0f)
        }
        for (x in 0 until sides) {
            idx.add(center); idx.add(center + 1 + x); idx.add(center + 2 + x)
        }
        return upload(p, n, idx)
    }

    private fun upload(
        positions: List<Float>,
        normals: List<Float>,
        indices: List<Int>
    ): Pair<VertexBuffer, IndexBuffer> {
        val vb = VertexBuffer.Builder()
            .vertexCount(positions.size / 3)
            .bufferCount(1)
            .attribute(
                VertexBuffer.VertexAttribute.POSITION, 0,
                VertexBuffer.AttributeType.FLOAT3, 0, 28
            )
            .attribute(
                VertexBuffer.VertexAttribute.TANGENTS, 0,
                VertexBuffer.AttributeType.FLOAT4, 12, 28
            )
            .build(engine)
        val strideFloats = 7
        val interleaved = FloatArray(positions.size / 3 * strideFloats)
        var vi = 0
        for (i in positions.indices step 3) {
            interleaved[vi++] = positions[i]
            interleaved[vi++] = positions[i + 1]
            interleaved[vi++] = positions[i + 2]
            interleaved[vi++] = normals[i]
            interleaved[vi++] = normals[i + 1]
            interleaved[vi++] = normals[i + 2]
            interleaved[vi++] = 1f
        }
        val pb = ByteBuffer.allocateDirect(interleaved.size * 4).order(ByteOrder.nativeOrder())
        interleaved.forEach { pb.putFloat(it) }; pb.flip()
        vb.setBufferAt(engine, 0, pb)

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        val ibb = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder())
        indices.forEach { ibb.putShort(it.toShort()) }; ibb.flip()
        ib.setBuffer(engine, ibb)
        return vb to ib
    }
}

/** Матрица 4x4 в column-major (как ожидает Filament). */
private object Mat4 {
    fun trs(
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f
    ): FloatArray {
        val cy = cos(yaw); val sny = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        val cr = cos(roll); val sr = sin(roll)
        // R = Ry * Rx * Rz
        val m = floatArrayOf(
            cy * cr + sny * sp * sr, cp * sr, -sny * cr + cy * sp * sr, 0f,
            -cy * sr + sny * sp * cr, cp * cr, sny * sr + cy * sp * cr, 0f,
            sny * cp, -sp, cy * cp, 0f,
            tx, ty, tz, 1f
        )
        for (c in 0..2) {
            m[c * 4] *= sx
            m[c * 4 + 1] *= sy
            m[c * 4 + 2] *= sz
        }
        return m
    }
}

/**
 * Базовая 3D-сущность. Владеет корневым Entity (Int) и списком примитивов с их
 * transform instances. Материалы и меши переиспользуются, называется destroy() для очистки.
 */
open class Model3D protected constructor(
    protected val engineRef: Engine,
    materials: FilamentMaterials
) {
    protected val transform: TransformManager = engineRef.transformManager
    protected val renderable: RenderableManager = engineRef.renderableManager
    internal val library = MeshLibrary(engineRef)
    protected val entities = ArrayList<Int>()
    protected val instances = ArrayList<Int>()
    protected val buffers = ArrayList<Pair<VertexBuffer, IndexBuffer>>()
    protected val materialInstances = ArrayList<MaterialInstance>()

    /** Корневая сущность модели (Int id). */
    val entity: Int = EntityManager.get().create()

    init {
        transform.create(entity)
    }

    protected fun addPart(
        mesh: Pair<VertexBuffer, IndexBuffer>,
        material: MaterialInstance?,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f,
        parent: Int = entity
    ): Int {
        val mi = material ?: return -1
        val part = EntityManager.get().create()
        val instance = transform.create(part)
        transform.setParent(instance, transform.getInstance(parent))
        transform.setTransform(instance, Mat4.trs(tx, ty, tz, sx, sy, sz, yaw, pitch, roll))
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.first, mesh.second)
            .material(0, mi)
            .boundingBox(com.google.android.filament.Box(floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f)))
            .castShadows(false)
            .receiveShadows(false)
            .build(engineRef, part)
        entities.add(part)
        instances.add(instance)
        buffers.add(mesh)
        materialInstances.add(mi)
        return part
    }

    protected fun setPartTransform(
        part: Int,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f
    ) {
        if (part < 0) return
        val i = entities.indexOf(part)
        if (i >= 0 && i < instances.size) {
            transform.setTransform(
                instances[i],
                Mat4.trs(tx, ty, tz, sx, sy, sz, yaw, pitch, roll)
            )
        }
    }

    fun setRootTransform(matrix: FloatArray) {
        transform.setTransform(transform.getInstance(entity), matrix)
    }

    open fun destroy() {
        entities.forEach { renderable.destroy(it) }
        instances.forEach { transform.destroy(it) }
        transform.destroy(transform.getInstance(entity))
        val em = EntityManager.get()
        em.destroy(entities.toIntArray())
        em.destroy(entity)
        buffers.distinct().forEach { (vb, ib) ->
            engineRef.destroyVertexBuffer(vb)
            engineRef.destroyIndexBuffer(ib)
        }
        entities.clear(); instances.clear(); buffers.clear(); materialInstances.clear()
    }
}

/**
 * Герой: торс-эллипсоид, сферическая голова, цилиндры конечностей, меч с отдельным клинком,
 * диск-щит и плащ-плоскость. Позы задаются через [setPose].
 */
open class Actor3D(
    engine: Engine,
    private val materials: FilamentMaterials
) : Model3D(engine, materials) {

    private var armorId: String = "leather"
    private var swordId: String = "iron"
    protected val bodyParts = ArrayList<Int>()
    private val swordParts = ArrayList<Int>()
    private val shieldPart: Int
    private var poseTime = 0f
    private var currentPose = Pose3D.IDLE

    private val skin = floatArrayOf(0.85f, 0.65f, 0.48f)
    private val steel = floatArrayOf(0.72f, 0.76f, 0.82f)
    private val darkSteel = floatArrayOf(0.35f, 0.38f, 0.44f)
    private val cloak = floatArrayOf(0.55f, 0.12f, 0.16f)

    init {
        val armorMat = materials.metal(engine, armorColor(armorId))
        val skinMat = materials.createStandard(engine, skin, 0f, 0.8f)
        val steelMat = materials.metal(engine, steel)
        val darkMat = materials.metal(engine, darkSteel)
        val cloakMat = materials.cloth(engine, cloak)

        bodyParts.add(addPart(library.sphere(), armorMat, 0f, 1.0f, 0f, 0.42f, 0.62f, 0.28f))
        bodyParts.add(addPart(library.sphere(), skinMat, 0f, 1.78f, 0f, 0.22f, 0.25f, 0.22f))
        bodyParts.add(addPart(library.cylinder(), armorMat, -0.18f, 0.42f, 0f, 0.13f, 0.84f, 0.13f))
        bodyParts.add(addPart(library.cylinder(), armorMat, 0.18f, 0.42f, 0f, 0.13f, 0.84f, 0.13f))
        bodyParts.add(addPart(library.cylinder(), armorMat, -0.52f, 1.05f, 0f, 0.11f, 0.62f, 0.11f, roll = -0.22f))
        bodyParts.add(addPart(library.cylinder(), armorMat, 0.52f, 1.05f, 0f, 0.11f, 0.62f, 0.11f, roll = 0.22f))

        swordParts.add(addPart(library.cylinder(), darkMat, 0.62f, 0.86f, 0.05f, 0.05f, 0.22f, 0.05f))
        swordParts.add(addPart(library.cone(), steelMat, 0.62f, 1.48f, 0.05f, 0.1f, 0.95f, 0.05f, pitch = PI.toFloat()))
        shieldPart = addPart(
            library.cylinder(), darkMat, -0.66f, 1.02f, 0.12f, 0.36f, 0.06f, 0.36f,
            roll = PI.toFloat() / 2f
        )
        addPart(library.box(), cloakMat, 0f, 1.02f, -0.3f, 0.62f, 0.9f, 0.03f)
    }

    fun setArmor(id: String) {
        if (armorId == id) return
        armorId = id
        val mat = materials.metal(engineRef, armorColor(id)) ?: return
        bodyParts.filter { it >= 0 }.forEach { renderable.setMaterialInstanceAt(it, 0, mat) }
    }

    fun setSword(id: String) {
        if (swordId == id) return
        swordId = id
        val mat = materials.metal(engineRef, swordColor(id)) ?: return
        swordParts.filter { it >= 0 }.forEach { renderable.setMaterialInstanceAt(it, 0, mat) }
    }

    private fun armorColor(id: String): FloatArray = when (id.lowercase()) {
        "iron", "steel" -> floatArrayOf(0.55f, 0.58f, 0.63f)
        "gold" -> floatArrayOf(0.85f, 0.66f, 0.2f)
        "dragon", "fire" -> floatArrayOf(0.6f, 0.15f, 0.12f)
        "shadow" -> floatArrayOf(0.16f, 0.17f, 0.22f)
        else -> floatArrayOf(0.42f, 0.3f, 0.2f)
    }

    private fun swordColor(id: String): FloatArray = when (id.lowercase()) {
        "gold" -> floatArrayOf(0.95f, 0.78f, 0.25f)
        "fire", "flame" -> floatArrayOf(0.95f, 0.35f, 0.1f)
        "ice" -> floatArrayOf(0.45f, 0.8f, 0.95f)
        "void", "shadow" -> floatArrayOf(0.3f, 0.15f, 0.45f)
        else -> floatArrayOf(0.72f, 0.76f, 0.82f)
    }

    /** Устанавливает позу и прогресс анимации [0..1]. */
    fun setPose(pose: Pose3D, progress: Float) {
        currentPose = pose
        poseTime = progress.coerceIn(0f, 1f)
        applyPose()
    }

    open fun update(dt: Float) {
        if (currentPose == Pose3D.IDLE) return
        poseTime = (poseTime + dt * 2.5f).coerceIn(0f, 1f)
        applyPose()
        if (poseTime >= 1f) {
            currentPose = Pose3D.IDLE
            applyPose()
        }
    }

    private fun applyPose() {
        val swing = when (currentPose) {
            Pose3D.ATTACK -> sin(poseTime * PI.toFloat())
            Pose3D.HURT -> -0.4f * sin(poseTime * PI.toFloat())
            Pose3D.BLOCK -> 0.5f
            Pose3D.IDLE -> 0f
        }
        val bob = if (currentPose == Pose3D.IDLE) 0f else 0.06f * sin(poseTime * PI.toFloat())
        setRootTransform(Mat4.trs(0f, bob, 0f, 1f, 1f, 1f, yaw = swing * 0.35f))
        swordParts.getOrNull(1)?.let { blade ->
            setPartTransform(
                blade, 0.62f, 1.48f, 0.05f, 0.1f, 0.95f, 0.05f,
                pitch = PI.toFloat() - swing * 1.4f
            )
        }
        setPartTransform(
            shieldPart, -0.66f + swing * 0.1f, 1.02f, 0.12f + swing * 0.3f,
            0.36f, 0.06f, 0.36f, roll = PI.toFloat() / 2f
        )
    }
}

/**
 * Монстр. Наследует Actor3D, чтобы подменять героя в сцене. Строится из примитивов:
 * slime, wolf, golem, bat, skeleton. Реализует idle-покачивание, вспышку при уроне и
 * погружение/уменьшение при смерти.
 */
class Monster3D(
    engine: Engine,
    monsterId: String,
    materials: FilamentMaterials = FilamentMaterials
) : Actor3D(engine, materials) {

    private val parts = ArrayList<Int>()
    private var animTime = 0f
    private var hurtTimer = 0f
    private var dying = false
    private var deathTime = 0f
    private val baseY: Float

    init {
        val bodyColor = monsterColor(monsterId)
        val body = materials.createStandard(engineRef, bodyColor, 0.05f, 0.65f)
        val eye = materials.createStandard(engineRef, floatArrayOf(1f, 0.25f, 0.1f), 0f, 0.3f)
        val dark = materials.stone(engineRef, floatArrayOf(0.16f, 0.16f, 0.18f))

        when (monsterType(monsterId)) {
            MonsterType.SLIME -> {
                parts.add(addPart(library.sphere(), body, 0f, 0.5f, 0f, 0.7f, 0.5f, 0.7f))
                parts.add(addPart(library.sphere(), eye, -0.22f, 0.62f, 0.6f, 0.09f, 0.09f, 0.05f))
                parts.add(addPart(library.sphere(), eye, 0.22f, 0.62f, 0.6f, 0.09f, 0.09f, 0.05f))
                baseY = 0f
            }
            MonsterType.WOLF -> {
                parts.add(addPart(library.sphere(), body, 0f, 0.6f, 0f, 0.45f, 0.32f, 0.95f))
                parts.add(addPart(library.sphere(), body, 0f, 0.75f, 0.95f, 0.3f, 0.28f, 0.35f))
                for (x in floatArrayOf(-0.32f, 0.32f)) {
                    for (z in floatArrayOf(-0.55f, 0.55f)) {
                        parts.add(addPart(library.cylinder(), dark, x, 0.25f, z, 0.09f, 0.5f, 0.09f))
                    }
                }
                baseY = 0f
            }
            MonsterType.GOLEM -> {
                parts.add(addPart(library.box(), body, 0f, 1.25f, 0f, 0.7f, 0.75f, 0.45f))
                parts.add(addPart(library.box(), body, 0f, 0.42f, 0f, 0.5f, 0.42f, 0.35f))
                parts.add(addPart(library.box(), dark, -0.85f, 1.2f, 0f, 0.22f, 0.6f, 0.22f))
                parts.add(addPart(library.box(), dark, 0.85f, 1.2f, 0f, 0.22f, 0.6f, 0.22f))
                parts.add(addPart(library.box(), body, 0f, 1.95f, 0f, 0.32f, 0.3f, 0.3f))
                baseY = 0f
            }
            MonsterType.BAT -> {
                parts.add(addPart(library.sphere(), body, 0f, 1.0f, 0f, 0.25f, 0.3f, 0.22f))
                parts.add(addPart(library.sphere(), dark, -0.65f, 1.05f, 0f, 0.55f, 0.08f, 0.35f, roll = 0.35f))
                parts.add(addPart(library.sphere(), dark, 0.65f, 1.05f, 0f, 0.55f, 0.08f, 0.35f, roll = -0.35f))
                parts.add(addPart(library.sphere(), eye, -0.1f, 1.05f, 0.2f, 0.05f, 0.05f, 0.03f))
                parts.add(addPart(library.sphere(), eye, 0.1f, 1.05f, 0.2f, 0.05f, 0.05f, 0.03f))
                baseY = 0.25f
            }
            MonsterType.SKELETON -> {
                parts.add(addPart(library.sphere(), body, 0f, 1.55f, 0f, 0.25f, 0.27f, 0.24f))
                parts.add(addPart(library.cylinder(), body, 0f, 0.95f, 0f, 0.12f, 0.8f, 0.12f))
                for (x in floatArrayOf(-0.3f, 0.3f)) {
                    parts.add(addPart(library.cylinder(), body, x, 0.35f, 0f, 0.08f, 0.7f, 0.08f))
                }
                baseY = 0f
            }
        }
        applyTransform()
    }

    fun hurt() { hurtTimer = 0.35f }

    fun die() { dying = true; deathTime = 0f }

    override fun update(dt: Float) {
        animTime += dt
        if (hurtTimer > 0f) hurtTimer = max(0f, hurtTimer - dt)
        if (dying) deathTime = max(1f, deathTime + dt * 0.8f)
        applyTransform()
    }

    private fun applyTransform() {
        val bob = if (dying) 0f else 0.04f * sin(animTime * 3f)
        val flash = if (hurtTimer > 0f) 0.06f * sin(hurtTimer * 60f) else 0f
        val sink = if (dying) -1.6f * deathTime else 0f
        val scale = if (dying) max(0.05f, 1f - deathTime) else 1f
        setRootTransform(Mat4.trs(flash, baseY + bob + sink, 0f, scale, scale, scale))
    }

    private enum class MonsterType { SLIME, WOLF, GOLEM, BAT, SKELETON }

    private fun monsterType(id: String): MonsterType = when (id.lowercase()) {
        "slime", "green_slime", "slime_green" -> MonsterType.SLIME
        "wolf", "wolf_alpha", "beast" -> MonsterType.WOLF
        "golem", "stone_golem", "rock" -> MonsterType.GOLEM
        "bat", "bat_king", "vampire" -> MonsterType.BAT
        "skeleton", "skeleton_archer", "undead" -> MonsterType.SKELETON
        else -> MonsterType.SLIME
    }

    private fun monsterColor(id: String): FloatArray = when (monsterType(id)) {
        MonsterType.SLIME -> floatArrayOf(0.25f, 0.72f, 0.32f)
        MonsterType.WOLF -> floatArrayOf(0.42f, 0.36f, 0.3f)
        MonsterType.GOLEM -> floatArrayOf(0.46f, 0.44f, 0.4f)
        MonsterType.BAT -> floatArrayOf(0.3f, 0.2f, 0.35f)
        MonsterType.SKELETON -> floatArrayOf(0.8f, 0.78f, 0.7f)
    }
}

/** Арена: пол, две дорожки, колонны, факелы и дальний фон. */
class Arena3D(
    engine: Engine,
    materials: FilamentMaterials
) : Model3D(engine, materials) {

    // Индексы сущностей факелов в массиве entities (3 пол/дорожки + 6 колонн).
    private val torchParts = ArrayList<Int>()
    private val torchX = ArrayList<Float>()
    private val torchY = ArrayList<Float>()
    private val torchZ = ArrayList<Float>()
    private var time = 0f

    init {
        val stone = materials.stone(engine, floatArrayOf(0.32f, 0.3f, 0.28f))
        val lane = materials.stone(engine, floatArrayOf(0.52f, 0.45f, 0.32f))
        val pillar = materials.stone(engine, floatArrayOf(0.42f, 0.4f, 0.38f))
        val fire = materials.createStandard(engine, floatArrayOf(1f, 0.55f, 0.12f), 0f, 0.3f)
        val backdrop = materials.createStandard(engine, floatArrayOf(0.08f, 0.09f, 0.14f), 0f, 1f)

        addPart(library.box(), stone, 0f, -0.15f, 0f, 14f, 0.3f, 14f)
        addPart(library.box(), lane, -2.2f, 0.005f, 0f, 1.6f, 0.02f, 10f)
        addPart(library.box(), lane, 2.2f, 0.005f, 0f, 1.6f, 0.02f, 10f)

        for (x in floatArrayOf(-6f, 6f)) {
            for (z in floatArrayOf(-4f, 0f, 4f)) {
                addPart(library.cylinder(), pillar, x, 1.5f, z, 0.28f, 3f, 0.28f)
                torchParts.add(addPart(library.sphere(), fire, x, 3.2f, z, 0.16f, 0.22f, 0.16f))
                torchX.add(x); torchY.add(3.2f); torchZ.add(z)
            }
        }
        addPart(library.box(), backdrop, 0f, 3f, -8f, 14f, 6f, 0.2f)
    }

    fun update(dt: Float) {
        time += dt
        for (i in torchParts.indices) {
            val s = 0.9f + 0.15f * sin(time * 6f + i)
            setPartTransform(
                torchParts[i],
                torchX[i], torchY[i], torchZ[i],
                s * 0.16f, s * 0.22f, s * 0.16f
            )
        }
    }
}

/**
 * Простая сцена с героем, монстром и ареной. Корневые entity (Int) нужно добавить
 * в FilamentEngine: addEntity(hero.entity), addEntity(arena.entity), addEntity(monster.entity).
 */
class ProceduralScene(private val engine: Engine) {
    val hero: Actor3D = Actor3D(engine, FilamentMaterials)
    var monster: Actor3D? = null
        private set
    val arena: Arena3D = Arena3D(engine, FilamentMaterials)

    fun setMonster(monsterId: String) {
        monster?.destroy()
        monster = Monster3D(engine, monsterId, FilamentMaterials)
    }

    fun attack() { hero.setPose(Pose3D.ATTACK, 0f) }
    fun heroHurt() { hero.setPose(Pose3D.HURT, 0f) }
    fun monsterHurt() { (monster as? Monster3D)?.hurt() }
    fun monsterDie() { (monster as? Monster3D)?.die() }

    fun update(dt: Float) {
        hero.update(dt)
        arena.update(dt)
        (monster as? Monster3D)?.update(dt)
    }

    fun destroy() {
        hero.destroy()
        monster?.destroy()
        arena.destroy()
        monster = null
    }
}
