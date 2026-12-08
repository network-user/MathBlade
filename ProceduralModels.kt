package com.mathblade.app.filament

import com.google.android.filament.Box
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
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
 * Геометрия, общая для всех процедурных моделей. Меши генерируются программно и кешируются.
 *
 * Нормали считаются на грани и усредняются по совпадающим позициям, поэтому сфера и
 * цилиндр получают гладкий силуэт без рёбер. Раскладка вершин та же, что была: позиция
 * FLOAT3 по смещению 0, нормаль FLOAT4 по смещению 12, шаг 28 байт.
 */
internal class MeshLibrary(private val engine: Engine) {
    private val cache = HashMap<String, Pair<VertexBuffer, IndexBuffer>>()

    fun box(): Pair<VertexBuffer, IndexBuffer> = cached("box") { createBox() }

    fun sphere(segments: Int = 20, rings: Int = 14): Pair<VertexBuffer, IndexBuffer> =
        cached("sphere_${segments}_${rings}") { createSphere(segments, rings) }

    fun cylinder(sides: Int = 14, capped: Boolean = true): Pair<VertexBuffer, IndexBuffer> =
        cached("cyl_${sides}_$capped") { createCylinder(sides, capped) }

    fun cone(sides: Int = 14): Pair<VertexBuffer, IndexBuffer> =
        cached("cone_$sides") { createCone(sides) }

    private fun cached(key: String, factory: () -> Pair<VertexBuffer, IndexBuffer>) =
        cache.getOrPut(key, factory)

    private fun createBox(): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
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
            for (i in 3..14 step 3) {
                p.add(f[i]); p.add(f[i + 1]); p.add(f[i + 2])
            }
            val base = p.size / 3 - 4
            idx.add(base); idx.add(base + 1); idx.add(base + 2)
            idx.add(base); idx.add(base + 2); idx.add(base + 3)
        }
        return upload(p, idx)
    }

    private fun createSphere(segments: Int, rings: Int): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        for (y in 0..rings) {
            val phi = (y.toFloat() / rings) * PI.toFloat()
            val sy = cos(phi)
            val r = sin(phi)
            for (x in 0..segments) {
                val theta = (x.toFloat() / segments) * 2f * PI.toFloat()
                p.add(r * cos(theta)); p.add(sy); p.add(r * sin(theta))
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
        return upload(p, idx)
    }

    private fun createCylinder(sides: Int, capped: Boolean): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            val nx = cos(a)
            val nz = sin(a)
            p.add(nx); p.add(-0.5f); p.add(nz)
            p.add(nx); p.add(0.5f); p.add(nz)
        }
        for (x in 0 until sides) {
            val a = x * 2
            idx.add(a); idx.add(a + 2); idx.add(a + 1)
            idx.add(a + 1); idx.add(a + 2); idx.add(a + 3)
        }
        if (capped) {
            for (top in booleanArrayOf(false, true)) {
                val y = if (top) 0.5f else -0.5f
                val center = p.size / 3
                p.add(0f); p.add(y); p.add(0f)
                for (x in 0..sides) {
                    val a = x.toFloat() / sides * 2f * PI.toFloat()
                    p.add(cos(a)); p.add(y); p.add(sin(a))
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
        return upload(p, idx)
    }

    private fun createCone(sides: Int): Pair<VertexBuffer, IndexBuffer> {
        val p = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        p.add(0f); p.add(0.5f); p.add(0f)
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            p.add(cos(a)); p.add(-0.5f); p.add(sin(a))
        }
        for (x in 0 until sides) {
            idx.add(0); idx.add(x + 2); idx.add(x + 1)
        }
        val center = p.size / 3
        p.add(0f); p.add(-0.5f); p.add(0f)
        for (x in 0..sides) {
            val a = x.toFloat() / sides * 2f * PI.toFloat()
            p.add(cos(a)); p.add(-0.5f); p.add(sin(a))
        }
        for (x in 0 until sides) {
            idx.add(center); idx.add(center + 1 + x); idx.add(center + 2 + x)
        }
        return upload(p, idx)
    }

    /**
     * Считает нормали из треугольников и усредняет их по вершинам с одинаковой
     * позицией: так сфера и цилиндр получают гладкую заливку одним цветом.
     */
    private fun upload(positions: List<Float>, indices: List<Int>): Pair<VertexBuffer, IndexBuffer> {
        val count = positions.size / 3
        val normals = FloatArray(count * 3)
        var i = 0
        while (i + 8 < indices.size) {
            val ia = indices[i] * 3
            val ib = indices[i + 1] * 3
            val ic = indices[i + 2] * 3
            val e1x = positions[ib] - positions[ia]
            val e1y = positions[ib + 1] - positions[ia + 1]
            val e1z = positions[ib + 2] - positions[ia + 2]
            val e2x = positions[ic] - positions[ia]
            val e2y = positions[ic + 1] - positions[ia + 1]
            val e2z = positions[ic + 2] - positions[ia + 2]
            val nx = e1y * e2z - e1z * e2y
            val ny = e1z * e2x - e1x * e2z
            val nz = e1x * e2y - e1y * e2x
            normals[ia] += nx; normals[ia + 1] += ny; normals[ia + 2] += nz
            normals[ib] += nx; normals[ib + 1] += ny; normals[ib + 2] += nz
            normals[ic] += nx; normals[ic + 1] += ny; normals[ic + 2] += nz
            i += 3
        }
        for (v in 0 until count) {
            val off = v * 3
            val len = sqrt(normals[off] * normals[off] + normals[off + 1] * normals[off + 1] +
                normals[off + 2] * normals[off + 2])
            if (len > 0.00001f) {
                normals[off] /= len
                normals[off + 1] /= len
                normals[off + 2] /= len
            } else {
                normals[off] = 0f
                normals[off + 1] = 1f
                normals[off + 2] = 0f
            }
        }

        val vb = VertexBuffer.Builder()
            .vertexCount(count)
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

        val interleaved = FloatArray(count * 7)
        var vi = 0
        for (v in 0 until count) {
            val off = v * 3
            interleaved[vi++] = positions[off]
            interleaved[vi++] = positions[off + 1]
            interleaved[vi++] = positions[off + 2]
            interleaved[vi++] = normals[off]
            interleaved[vi++] = normals[off + 1]
            interleaved[vi++] = normals[off + 2]
            interleaved[vi++] = 1f
        }
        val pb = ByteBuffer.allocateDirect(interleaved.size * 4).order(ByteOrder.nativeOrder())
        interleaved.forEach { pb.putFloat(it) }
        pb.flip()
        vb.setBufferAt(engine, 0, pb)

        val ib = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        val ibb = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder())
        indices.forEach { ibb.putShort(it.toShort()) }
        ibb.flip()
        ib.setBuffer(engine, ibb)
        return vb to ib
    }
}

/** Матрица 4x4 в column-major (как ожидает Filament). */
internal object Mat4 {
    fun trs(
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f
    ): FloatArray {
        val cy = cos(yaw); val sny = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        val cr = cos(roll); val sr = sin(roll)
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

    fun identity(): FloatArray = trs(0f, 0f, 0f, 1f, 1f, 1f)
}

/**
 * Базовая сущность сцены: корень, суставы без геометрии и части с геометрией.
 *
 * Сустав — пустая сущность с transform, к которой прикреплены части и другие
 * суставы. Поворот сустава двигает всё поддерево, поэтому анимация задаётся
 * углами (плечо, локоть, бедро), а не пересчётом мировых координат каждой части.
 */
open class Model3D protected constructor(
    protected val engineRef: Engine,
    materials: FilamentMaterials
) {
    protected val transform: TransformManager = engineRef.transformManager
    protected val renderable: RenderableManager = engineRef.renderableManager
    internal val library = MeshLibrary(engineRef)

    private val partEntities = ArrayList<Int>()
    private val jointEntities = ArrayList<Int>()
    private val nodeInstances = HashMap<Int, Int>()
    private val nodePos = HashMap<Int, FloatArray>()
    private val nodeScale = HashMap<Int, FloatArray>()
    private val buffers = ArrayList<Pair<VertexBuffer, IndexBuffer>>()
    private val materialInstances = ArrayList<MaterialInstance>()

    /** Корневая сущность модели (Int id). */
    val entity: Int = EntityManager.get().create()

    init {
        transform.create(entity)
        nodeInstances[entity] = transform.getInstance(entity)
        nodePos[entity] = floatArrayOf(0f, 0f, 0f)
        nodeScale[entity] = floatArrayOf(1f, 1f, 1f)
    }

    /**
     * Добавляет часть с геометрией. [parent] — сустав или корень: часть
     * наследует его поворот и смещается по локальным координатам.
     */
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
        nodeInstances[part] = instance
        nodePos[part] = floatArrayOf(tx, ty, tz)
        nodeScale[part] = floatArrayOf(sx, sy, sz)
        transform.setParent(instance, transform.getInstance(parent))
        transform.setTransform(instance, Mat4.trs(tx, ty, tz, sx, sy, sz, yaw, pitch, roll))
        RenderableManager.Builder(1)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.first, mesh.second)
            .material(0, mi)
            .boundingBox(Box(floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f)))
            .castShadows(false)
            .receiveShadows(false)
            .build(engineRef, part)
        partEntities.add(part)
        buffers.add(mesh)
        materialInstances.add(mi)
        return part
    }

    /** Добавляет пустой сустав: точка вращения для частей и вложенных суставов. */
    protected fun addJoint(
        parent: Int,
        tx: Float, ty: Float, tz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f
    ): Int {
        val joint = EntityManager.get().create()
        val instance = transform.create(joint)
        nodeInstances[joint] = instance
        nodePos[joint] = floatArrayOf(tx, ty, tz)
        nodeScale[joint] = floatArrayOf(1f, 1f, 1f)
        transform.setParent(instance, transform.getInstance(parent))
        transform.setTransform(instance, Mat4.trs(tx, ty, tz, 1f, 1f, 1f, yaw, pitch, roll))
        jointEntities.add(joint)
        return joint
    }

    /** Поворот сустава вокруг сохранённой позиции; масштаб остаётся единичным. */
    protected fun setJoint(joint: Int, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f) {
        val instance = nodeInstances[joint] ?: return
        val pos = nodePos[joint] ?: return
        transform.setTransform(instance, Mat4.trs(pos[0], pos[1], pos[2], 1f, 1f, 1f, yaw, pitch, roll))
    }

    /** Масштаб части при сохранённой позиции и нулевом повороте. */
    protected fun setPartScale(part: Int, sx: Float, sy: Float, sz: Float) {
        val instance = nodeInstances[part] ?: return
        val pos = nodePos[part] ?: return
        nodeScale[part] = floatArrayOf(sx, sy, sz)
        transform.setTransform(instance, Mat4.trs(pos[0], pos[1], pos[2], sx, sy, sz))
    }

    /** Сдвиг и масштаб части с поворотом: для покачиваний и падения. */
    protected fun setPartTransform(
        part: Int,
        tx: Float, ty: Float, tz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f
    ) {
        val instance = nodeInstances[part] ?: return
        nodePos[part] = floatArrayOf(tx, ty, tz)
        nodeScale[part] = floatArrayOf(sx, sy, sz)
        transform.setTransform(instance, Mat4.trs(tx, ty, tz, sx, sy, sz, yaw, pitch, roll))
    }

    fun setRootTransform(matrix: FloatArray) {
        transform.setTransform(transform.getInstance(entity), matrix)
    }

    /** Кадр анимации; переопределяется моделями с собственным движением. */
    open fun update(dt: Float) {}

    open fun destroy() {
        partEntities.forEach { renderable.destroy(it) }
        nodeInstances.values.forEach { transform.destroy(it) }
        val em = EntityManager.get()
        val all = IntArray(partEntities.size + jointEntities.size + 1)
        var i = 0
        partEntities.forEach { all[i++] = it }
        jointEntities.forEach { all[i++] = it }
        all[i] = entity
        em.destroy(all)
        buffers.distinct().forEach { (vb, ib) ->
            engineRef.destroyVertexBuffer(vb)
            engineRef.destroyIndexBuffer(ib)
        }
        partEntities.clear(); jointEntities.clear(); nodeInstances.clear()
        buffers.clear(); materialInstances.clear()
    }
}

/**
 * Герой с подвижными суставами: бёдра, колени, плечи, локти, шея.
 *
 * Материалы по доспеху перекрашивают корпус и конечности, клинок берёт цвет
 * меча. Позы задаются углами в [applyPose] и плавно возвращаются в стойку.
 */
open class Actor3D(
    engine: Engine,
    private val materials: FilamentMaterials
) : Model3D(engine, materials) {

    private var armorId: String = "leather"
    private var swordId: String = "iron"

    private val armorParts = ArrayList<Int>()
    private val swordParts = ArrayList<Int>()

    private lateinit var pelvis: Int
    private lateinit var neck: Int
    private lateinit var shoulderR: Int
    private lateinit var elbowR: Int
    private lateinit var shoulderL: Int
    private lateinit var elbowL: Int
    private lateinit var hipR: Int
    private lateinit var kneeR: Int
    private lateinit var hipL: Int
    private lateinit var kneeL: Int
    private var torsoPart: Int = -1
    private var cloakPart: Int = -1

    private var poseTime = 0f
    private var idleTime = 0f
    private var currentPose = Pose3D.IDLE

    private val skin = floatArrayOf(0.86f, 0.67f, 0.50f)
    private val steel = floatArrayOf(0.74f, 0.78f, 0.84f)
    private val darkSteel = floatArrayOf(0.30f, 0.33f, 0.39f)
    private val leatherBrown = floatArrayOf(0.44f, 0.30f, 0.19f)
    private val cloakRed = floatArrayOf(0.52f, 0.14f, 0.18f)

    init {
        val armorMat = materials.metal(engine, armorColor(armorId))
        val skinMat = materials.createStandard(engine, skin, 0f, 0.85f)
        val steelMat = materials.metal(engine, steel)
        val darkMat = materials.metal(engine, darkSteel)
        val woodMat = materials.createStandard(engine, leatherBrown, 0f, 0.9f)
        val cloakMat = materials.cloth(engine, cloakRed)

        pelvis = addJoint(entity, 0f, 0.92f, 0f)

        torsoPart = addPart(
            library.sphere(20, 14), armorMat,
            0f, 0.30f, 0f, 0.30f, 0.34f, 0.22f, parent = pelvis
        )
        armorParts.add(torsoPart)
        val chest = addPart(
            library.box(), darkMat,
            0f, 0.34f, 0.16f, 0.26f, 0.20f, 0.05f, parent = pelvis
        )
        armorParts.add(chest)
        val belt = addPart(
            library.cylinder(16), darkMat,
            0f, 0.03f, 0f, 0.30f, 0.07f, 0.24f, parent = pelvis
        )
        armorParts.add(belt)
        cloakPart = addPart(
            library.box(), cloakMat,
            0f, 0.16f, -0.20f, 0.36f, 0.62f, 0.03f, parent = pelvis
        )

        neck = addJoint(pelvis, 0f, 0.64f, 0f)
        armorParts.add(addPart(library.sphere(16, 12), skinMat, 0f, 0.10f, 0f, 0.15f, 0.17f, 0.15f, parent = neck))
        armorParts.add(addPart(library.sphere(16, 12), armorMat, 0f, 0.17f, -0.01f, 0.18f, 0.13f, 0.18f, parent = neck))
        addPart(library.sphere(10, 8), darkMat, -0.06f, 0.11f, 0.14f, 0.025f, 0.025f, 0.02f, parent = neck)
        addPart(library.sphere(10, 8), darkMat, 0.06f, 0.11f, 0.14f, 0.025f, 0.025f, 0.02f, parent = neck)

        shoulderR = addJoint(pelvis, 0.34f, 0.50f, 0f)
        armorParts.add(addPart(library.sphere(14, 10), armorMat, 0f, 0f, 0f, 0.13f, 0.11f, 0.13f, parent = shoulderR))
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.15f, 0f, 0.075f, 0.30f, 0.075f, parent = shoulderR))
        elbowR = addJoint(shoulderR, 0f, -0.30f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.13f, 0f, 0.065f, 0.26f, 0.065f, parent = elbowR))
        swordParts.add(addPart(library.cylinder(10), woodMat, 0f, -0.24f, 0.02f, 0.035f, 0.16f, 0.035f, parent = elbowR))
        swordParts.add(addPart(library.box(), steelMat, 0f, -0.62f, 0.02f, 0.035f, 0.62f, 0.012f, parent = elbowR))
        swordParts.add(addPart(library.box(), darkMat, 0f, -0.34f, 0.02f, 0.10f, 0.025f, 0.03f, parent = elbowR))

        shoulderL = addJoint(pelvis, -0.34f, 0.50f, 0f)
        armorParts.add(addPart(library.sphere(14, 10), armorMat, 0f, 0f, 0f, 0.13f, 0.11f, 0.13f, parent = shoulderL))
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.15f, 0f, 0.075f, 0.30f, 0.075f, parent = shoulderL))
        elbowL = addJoint(shoulderL, 0f, -0.30f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.13f, 0f, 0.065f, 0.26f, 0.065f, parent = elbowL))
        addPart(
            library.cylinder(20), darkMat,
            -0.02f, -0.18f, 0.10f, 0.24f, 0.04f, 0.24f,
            pitch = PI.toFloat() / 2f, parent = elbowL
        )

        hipR = addJoint(pelvis, 0.15f, -0.06f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.21f, 0f, 0.085f, 0.40f, 0.085f, parent = hipR))
        kneeR = addJoint(hipR, 0f, -0.42f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.20f, 0f, 0.070f, 0.38f, 0.070f, parent = kneeR))
        armorParts.add(addPart(library.box(), darkMat, 0f, -0.40f, 0.06f, 0.10f, 0.06f, 0.18f, parent = kneeR))

        hipL = addJoint(pelvis, -0.15f, -0.06f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.21f, 0f, 0.085f, 0.40f, 0.085f, parent = hipL))
        kneeL = addJoint(hipL, 0f, -0.42f, 0f)
        armorParts.add(addPart(library.cylinder(12), armorMat, 0f, -0.20f, 0f, 0.070f, 0.38f, 0.070f, parent = kneeL))
        armorParts.add(addPart(library.box(), darkMat, 0f, -0.40f, 0.06f, 0.10f, 0.06f, 0.18f, parent = kneeL))

        applyPose()
    }

    fun setArmor(id: String) {
        if (armorId == id) return
        armorId = id
        val mat = materials.metal(engineRef, armorColor(id)) ?: return
        armorParts.filter { it >= 0 }.forEach { renderable.setMaterialInstanceAt(it, 0, mat) }
    }

    fun setSword(id: String) {
        if (swordId == id) return
        swordId = id
        val mat = materials.metal(engineRef, swordColor(id)) ?: return
        swordParts.filter { it >= 0 }.forEach { renderable.setMaterialInstanceAt(it, 0, mat) }
    }

    private fun armorColor(id: String): FloatArray = when (id.lowercase()) {
        "iron", "steel", "chainmail" -> floatArrayOf(0.56f, 0.60f, 0.66f)
        "gold" -> floatArrayOf(0.86f, 0.67f, 0.21f)
        "dragon", "fire" -> floatArrayOf(0.61f, 0.16f, 0.13f)
        "shadow" -> floatArrayOf(0.17f, 0.18f, 0.23f)
        else -> floatArrayOf(0.43f, 0.31f, 0.21f)
    }

    private fun swordColor(id: String): FloatArray = when (id.lowercase()) {
        "gold", "caravan" -> floatArrayOf(0.95f, 0.79f, 0.26f)
        "fire", "flame" -> floatArrayOf(0.96f, 0.36f, 0.11f)
        "ice", "remainder" -> floatArrayOf(0.46f, 0.81f, 0.96f)
        "void", "shadow", "archmage" -> floatArrayOf(0.55f, 0.35f, 0.85f)
        else -> floatArrayOf(0.73f, 0.77f, 0.83f)
    }

    /** Устанавливает позу и прогресс анимации [0..1]. */
    fun setPose(pose: Pose3D, progress: Float) {
        currentPose = pose
        poseTime = progress.coerceIn(0f, 1f)
        applyPose()
    }

    override fun update(dt: Float) {
        idleTime += dt
        if (currentPose == Pose3D.IDLE) {
            applyPose()
            return
        }
        poseTime = (poseTime + dt * 2.2f).coerceIn(0f, 1f)
        applyPose()
        if (poseTime >= 1f) {
            currentPose = Pose3D.IDLE
            poseTime = 0f
            applyPose()
        }
    }

    /**
     * Поза строится из углов суставов. Замах и удар идут через плечо и локоть:
     * корпус доворачивается, вес переносится на переднюю ногу.
     */
    private fun applyPose() {
        val breath = sin(idleTime * 1.6f)
        var rootX = 0f
        var torsoYaw = 0f
        var shoulderRPitch = 0.06f
        var elbowRPitch = -0.30f
        var shoulderLPitch = 0.10f
        var elbowLPitch = -0.45f
        var hipPitch = 0f
        var kneePitch = 0f
        var cloakSwing = 0f

        when (currentPose) {
            Pose3D.IDLE -> {
                shoulderRPitch += breath * 0.03f
                shoulderLPitch -= breath * 0.03f
                hipPitch = 0f
                kneePitch = 0f
            }
            Pose3D.ATTACK -> {
                when {
                    poseTime < 0.34f -> {
                        val k = poseTime / 0.34f
                        torsoYaw = -0.42f * k
                        shoulderRPitch = 0.06f - 2.0f * k
                        elbowRPitch = -0.30f - 1.1f * k
                        hipPitch = -0.18f * k
                        kneePitch = 0.24f * k
                        cloakSwing = -0.35f * k
                        rootX = -0.05f * k
                    }
                    poseTime < 0.62f -> {
                        val s = (poseTime - 0.34f) / 0.28f
                        torsoYaw = -0.42f + 0.95f * s
                        shoulderRPitch = -1.94f + 2.7f * s
                        elbowRPitch = -1.40f + 1.2f * s
                        hipPitch = -0.18f + 0.36f * s
                        kneePitch = 0.24f - 0.12f * s
                        cloakSwing = -0.35f + 0.85f * s
                        rootX = -0.05f + 0.20f * s
                    }
                    else -> {
                        val r = (poseTime - 0.62f) / 0.38f
                        torsoYaw = 0.53f * (1f - r)
                        shoulderRPitch = 0.76f * (1f - r) + 0.06f
                        elbowRPitch = -0.20f * (1f - r) - 0.30f
                        hipPitch = 0.18f * (1f - r)
                        kneePitch = 0.12f * (1f - r)
                        cloakSwing = 0.50f * (1f - r)
                        rootX = 0.15f * (1f - r)
                    }
                }
            }
            Pose3D.HURT -> {
                val k = sin(poseTime * PI.toFloat())
                torsoYaw = -0.12f * k
                shoulderRPitch = 0.06f - 0.55f * k
                elbowRPitch = -0.30f - 0.75f * k
                shoulderLPitch = 0.10f - 0.55f * k
                elbowLPitch = -0.45f - 0.75f * k
                hipPitch = 0.22f * k
                kneePitch = 0.20f * k
                cloakSwing = -0.55f * k
                rootX = -0.16f * k
            }
            Pose3D.BLOCK -> {
                shoulderLPitch = -1.15f
                elbowLPitch = -1.35f
                shoulderRPitch = -0.30f
                elbowRPitch = -1.10f
                hipPitch = -0.12f
                kneePitch = 0.30f
                torsoYaw = -0.10f
            }
        }

        setRootTransform(Mat4.trs(rootX, 0f, 0f, 1f, 1f, 1f, yaw = torsoYaw * 0.35f, pitch = 0f))
        setJoint(pelvis, yaw = torsoYaw * 0.35f, pitch = -hipPitch * 0.25f)
        setJoint(shoulderR, pitch = shoulderRPitch)
        setJoint(elbowR, pitch = elbowRPitch)
        setJoint(shoulderL, pitch = shoulderLPitch)
        setJoint(elbowL, pitch = elbowLPitch)
        setJoint(hipR, pitch = hipPitch)
        setJoint(kneeR, pitch = kneePitch)
        setJoint(hipL, pitch = -hipPitch * 0.6f)
        setJoint(kneeL, pitch = kneePitch * 0.7f)
        setJoint(neck, yaw = -torsoYaw * 0.25f, pitch = breath * 0.02f)
        if (cloakPart >= 0) {
            setPartTransform(
                cloakPart,
                0f, 0.16f, -0.20f - cloakSwing * 0.10f,
                0.36f, 0.62f, 0.03f,
                pitch = cloakSwing * 0.25f
            )
        }
        if (torsoPart >= 0) {
            setPartScale(torsoPart, 0.30f + breath * 0.004f, 0.34f + breath * 0.006f, 0.22f)
        }
    }
}

/** Тип существа: от него зависит набор частей и характер движения. */
private enum class MonsterKind { SLIME, WOLF, GOLEM, BAT, SKELETON }

/**
 * Монстр из отдельных частей: голова, корпус, конечности, крылья или хвост.
 * Каждая часть прикреплена к своему суставу, поэтому у существа видно
 * собственное движение, а не покачивание одного силуэта.
 */
class Monster3D(
    engine: Engine,
    monsterId: String,
    materials: FilamentMaterials = FilamentMaterials
) : Model3D(engine, materials) {

    private val kind: MonsterKind
    private var time = 0f
    private var hurtTimer = 0f
    private var dying = false
    private var deathTime = 0f

    private var bodyPart = -1
    private var headJoint = -1
    private var wingL = -1
    private var wingR = -1
    private var tailJoint = -1
    private var tailTip = -1
    private val legs = ArrayList<Int>()
    private val arms = ArrayList<Int>()
    private val glows = ArrayList<Int>()

    private val baseY: Float

    init {
        val tint = monsterColor(monsterId)
        val bodyMat = materials.createStandard(engineRef, tint, 0.05f, 0.70f)
        val eyeMat = materials.createStandard(engineRef, floatArrayOf(1f, 0.32f, 0.12f), 0f, 0.35f)
        val darkMat = materials.stone(engineRef, floatArrayOf(0.15f, 0.15f, 0.18f))
        val boneMat = materials.createStandard(engineRef, floatArrayOf(0.84f, 0.82f, 0.74f), 0f, 0.85f)

        kind = monsterKind(monsterId)

        when (kind) {
            MonsterKind.SLIME -> {
                val root = addJoint(entity, 0f, 0f, 0f)
                bodyPart = addPart(
                    library.sphere(22, 16), bodyMat,
                    0f, 0.52f, 0f, 0.68f, 0.50f, 0.68f, parent = root
                )
                headJoint = root
                addPart(library.sphere(12, 10), eyeMat, -0.20f, 0.66f, 0.56f, 0.09f, 0.09f, 0.05f, parent = root)
                addPart(library.sphere(12, 10), eyeMat, 0.20f, 0.66f, 0.56f, 0.09f, 0.09f, 0.05f, parent = root)
                addPart(library.sphere(12, 10), bodyMat, -0.34f, 0.80f, -0.10f, 0.16f, 0.16f, 0.16f, parent = root)
                addPart(library.sphere(12, 10), bodyMat, 0.36f, 0.88f, -0.14f, 0.11f, 0.11f, 0.11f, parent = root)
                baseY = 0f
            }
            MonsterKind.WOLF -> {
                val root = addJoint(entity, 0f, 0.62f, 0f)
                bodyPart = addPart(
                    library.sphere(20, 14), bodyMat,
                    0f, 0f, 0f, 0.42f, 0.32f, 0.92f, parent = root
                )
                headJoint = addJoint(root, 0f, 0.14f, 0.86f)
                addPart(library.sphere(16, 12), bodyMat, 0f, 0.04f, 0.10f, 0.28f, 0.26f, 0.32f, parent = headJoint)
                addPart(library.cone(12), bodyMat, 0f, 0.02f, 0.36f, 0.13f, 0.20f, 0.13f, pitch = PI.toFloat() / 2f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, -0.11f, 0.10f, 0.26f, 0.045f, 0.045f, 0.03f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, 0.11f, 0.10f, 0.26f, 0.045f, 0.045f, 0.03f, parent = headJoint)
                addPart(library.cone(10), darkMat, -0.14f, 0.24f, 0.06f, 0.07f, 0.18f, 0.07f, parent = headJoint)
                addPart(library.cone(10), darkMat, 0.14f, 0.24f, 0.06f, 0.07f, 0.18f, 0.07f, parent = headJoint)
                for (x in floatArrayOf(-0.26f, 0.26f)) {
                    for (z in floatArrayOf(-0.52f, 0.52f)) {
                        val hip = addJoint(root, x, -0.20f, z)
                        addPart(library.cylinder(10), darkMat, 0f, -0.20f, 0f, 0.085f, 0.40f, 0.085f, parent = hip)
                        addPart(library.box(), darkMat, 0f, -0.40f, 0.05f, 0.10f, 0.06f, 0.16f, parent = hip)
                        legs.add(hip)
                    }
                }
                tailJoint = addJoint(root, 0f, 0.04f, -0.86f)
                addPart(library.cylinder(10), bodyMat, 0f, 0f, -0.20f, 0.09f, 0.40f, 0.09f, pitch = PI.toFloat() / 2f, parent = tailJoint)
                tailTip = addJoint(tailJoint, 0f, 0f, -0.42f)
                addPart(library.cone(10), bodyMat, 0f, 0f, -0.18f, 0.11f, 0.36f, 0.11f, pitch = -PI.toFloat() / 2f, parent = tailTip)
                baseY = 0f
            }
            MonsterKind.GOLEM -> {
                val root = addJoint(entity, 0f, 0f, 0f)
                bodyPart = addPart(
                    library.box(), bodyMat,
                    0f, 1.20f, 0f, 0.62f, 0.72f, 0.42f, parent = root
                )
                headJoint = addJoint(root, 0f, 1.62f, 0f)
                addPart(library.box(), bodyMat, 0f, 0.16f, 0f, 0.32f, 0.30f, 0.30f, parent = headJoint)
                addPart(library.box(), eyeMat, -0.10f, 0.18f, 0.16f, 0.07f, 0.05f, 0.02f, parent = headJoint)
                addPart(library.box(), eyeMat, 0.10f, 0.18f, 0.16f, 0.07f, 0.05f, 0.02f, parent = headJoint)
                for (x in floatArrayOf(-0.80f, 0.80f)) {
                    val shoulder = addJoint(root, x, 1.40f, 0f)
                    addPart(library.box(), darkMat, 0f, -0.30f, 0f, 0.22f, 0.60f, 0.22f, parent = shoulder)
                    addPart(library.box(), bodyMat, 0f, -0.68f, 0f, 0.26f, 0.24f, 0.26f, parent = shoulder)
                    arms.add(shoulder)
                }
                for (x in floatArrayOf(-0.26f, 0.26f)) {
                    val hip = addJoint(root, x, 0.60f, 0f)
                    addPart(library.box(), bodyMat, 0f, -0.28f, 0f, 0.24f, 0.56f, 0.24f, parent = hip)
                    addPart(library.box(), darkMat, 0f, -0.58f, 0.04f, 0.28f, 0.10f, 0.32f, parent = hip)
                    legs.add(hip)
                }
                glows.add(addPart(library.sphere(12, 10), eyeMat, 0f, 1.16f, 0.22f, 0.10f, 0.10f, 0.05f, parent = root))
                baseY = 0f
            }
            MonsterKind.BAT -> {
                val root = addJoint(entity, 0f, 0.30f, 0f)
                bodyPart = addPart(
                    library.sphere(18, 14), bodyMat,
                    0f, 1.05f, 0f, 0.24f, 0.30f, 0.22f, parent = root
                )
                headJoint = addJoint(root, 0f, 1.05f, 0.06f)
                addPart(library.sphere(14, 12), bodyMat, 0f, 0.24f, 0.06f, 0.16f, 0.15f, 0.15f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, -0.06f, 0.28f, 0.18f, 0.04f, 0.04f, 0.03f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, 0.06f, 0.28f, 0.18f, 0.04f, 0.04f, 0.03f, parent = headJoint)
                addPart(library.cone(10), bodyMat, -0.09f, 0.40f, 0.04f, 0.06f, 0.16f, 0.06f, parent = headJoint)
                addPart(library.cone(10), bodyMat, 0.09f, 0.40f, 0.04f, 0.06f, 0.16f, 0.06f, parent = headJoint)
                wingL = addJoint(root, -0.18f, 1.10f, 0f)
                addPart(library.box(), darkMat, -0.42f, 0f, 0f, 0.82f, 0.04f, 0.34f, parent = wingL)
                wingR = addJoint(root, 0.18f, 1.10f, 0f)
                addPart(library.box(), darkMat, 0.42f, 0f, 0f, 0.82f, 0.04f, 0.34f, parent = wingR)
                baseY = 0f
            }
            MonsterKind.SKELETON -> {
                val root = addJoint(entity, 0f, 0f, 0f)
                bodyPart = addPart(
                    library.cylinder(12), boneMat,
                    0f, 1.10f, 0f, 0.09f, 0.66f, 0.09f, parent = root
                )
                for (i in 0 until 3) {
                    addPart(
                        library.sphere(14, 10), boneMat,
                        0f, 1.32f - i * 0.14f, 0f,
                        0.26f - i * 0.03f, 0.05f, 0.16f, parent = root
                    )
                }
                headJoint = addJoint(root, 0f, 1.50f, 0f)
                addPart(library.sphere(16, 12), boneMat, 0f, 0.10f, 0f, 0.17f, 0.18f, 0.16f, parent = headJoint)
                addPart(library.box(), darkMat, 0f, 0.06f, 0.13f, 0.14f, 0.05f, 0.04f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, -0.06f, 0.10f, 0.12f, 0.035f, 0.035f, 0.02f, parent = headJoint)
                addPart(library.sphere(10, 8), eyeMat, 0.06f, 0.10f, 0.12f, 0.035f, 0.035f, 0.02f, parent = headJoint)
                for (x in floatArrayOf(-0.30f, 0.30f)) {
                    val shoulder = addJoint(root, x, 1.36f, 0f)
                    addPart(library.cylinder(10), boneMat, 0f, -0.24f, 0f, 0.045f, 0.50f, 0.045f, parent = shoulder)
                    addPart(library.cylinder(10), boneMat, 0f, -0.52f, 0f, 0.035f, 0.18f, 0.035f, parent = shoulder)
                    arms.add(shoulder)
                }
                for (x in floatArrayOf(-0.13f, 0.13f)) {
                    val hip = addJoint(root, x, 0.76f, 0f)
                    addPart(library.cylinder(10), boneMat, 0f, -0.34f, 0f, 0.055f, 0.68f, 0.055f, parent = hip)
                    addPart(library.box(), darkMat, 0f, -0.70f, 0.05f, 0.11f, 0.06f, 0.20f, parent = hip)
                    legs.add(hip)
                }
                baseY = 0f
            }
        }
        applyTransform()
    }

    fun hurt() {
        hurtTimer = 0.36f
    }

    fun die() {
        dying = true
        deathTime = 0f
    }

    override fun update(dt: Float) {
        time += dt
        if (hurtTimer > 0f) hurtTimer = max(0f, hurtTimer - dt)
        if (dying) deathTime = min(1f, deathTime + dt * 1.1f)
        applyTransform()
    }

    private fun applyTransform() {
        val flash = if (hurtTimer > 0f) 0.05f * sin(hurtTimer * 55f) else 0f
        val sink = if (dying) -1.7f * deathTime else 0f
        val scale = if (dying) max(0.05f, 1f - deathTime) else 1f
        val bob = if (dying) 0f else 0.035f * sin(time * 2.6f)
        val swayX = if (dying) 0f else 0.05f * sin(time * 0.9f)

        val extraY = when (kind) {
            MonsterKind.SLIME -> if (dying) 0f else 0.06f * abs(sin(time * 2.4f))
            MonsterKind.BAT -> if (dying) 0f else 0.28f * sin(time * 1.7f)
            else -> 0f
        }
        setRootTransform(Mat4.trs(flash + swayX, baseY + bob + extraY + sink, 0f, scale, scale, scale))

        when (kind) {
            MonsterKind.SLIME -> {
                val squash = 1f + 0.06f * sin(time * 4.2f)
                if (bodyPart >= 0) {
                    setPartScale(bodyPart, 0.68f / squash, 0.50f * squash, 0.68f / squash)
                }
            }
            MonsterKind.WOLF -> {
                val stride = sin(time * 4.0f)
                legs.forEachIndexed { index, hip ->
                    val phase = if (index % 2 == 0) stride else -stride
                    setJoint(hip, pitch = phase * 0.42f)
                }
                setJoint(tailJoint!!, yaw = sin(time * 2.8f) * 0.35f)
                setJoint(tailTip!!, yaw = sin(time * 2.8f - 0.7f) * 0.45f)
                setJoint(headJoint, pitch = 0.06f * sin(time * 1.6f))
            }
            MonsterKind.GOLEM -> {
                val swing = sin(time * 1.5f)
                arms.forEachIndexed { index, arm ->
                    val phase = if (index == 0) swing else -swing
                    setJoint(arm, pitch = phase * 0.16f)
                }
                setJoint(headJoint, yaw = sin(time * 0.9f) * 0.12f)
            }
            MonsterKind.BAT -> {
                val flap = sin(time * 9.0f)
                setJoint(wingL, roll = flap * 0.75f)
                setJoint(wingR, roll = -flap * 0.75f)
                setJoint(headJoint, pitch = 0.10f * sin(time * 2.2f))
            }
            MonsterKind.SKELETON -> {
                val swing = sin(time * 1.8f)
                arms.forEachIndexed { index, arm ->
                    setJoint(arm, pitch = if (index == 0) swing * 0.22f else -swing * 0.18f)
                }
                setJoint(headJoint, yaw = sin(time * 1.1f) * 0.18f, pitch = 0.05f * sin(time * 2.4f))
            }
        }
    }

    private fun monsterKind(id: String): MonsterKind = when (id.lowercase()) {
        "wolf_sub", "wolf", "wolf_alpha", "beast", "root_beast" -> MonsterKind.WOLF
        "golem_rem1", "golem_rem2", "golem", "stone_golem", "rock" -> MonsterKind.GOLEM
        "bat_mul", "bat", "bat_king", "vampire" -> MonsterKind.BAT
        "tax_div", "usurer_pct", "griffin_pow", "scribe_combo", "chronicler", "archchancellor" ->
            MonsterKind.SKELETON
        else -> MonsterKind.SLIME
    }

    private fun monsterColor(id: String): FloatArray = when (monsterKind(id)) {
        MonsterKind.SLIME -> floatArrayOf(0.28f, 0.74f, 0.34f)
        MonsterKind.WOLF -> floatArrayOf(0.44f, 0.37f, 0.30f)
        MonsterKind.GOLEM -> floatArrayOf(0.47f, 0.45f, 0.41f)
        MonsterKind.BAT -> floatArrayOf(0.33f, 0.22f, 0.38f)
        MonsterKind.SKELETON -> floatArrayOf(0.80f, 0.78f, 0.70f)
    }
}

/** Арена: подиум, две дорожки, колонны с факелами, задник и медленный снег. */
class Arena3D(
    engine: Engine,
    materials: FilamentMaterials
) : Model3D(engine, materials) {

    private val torchParts = ArrayList<Int>()
    private val torchBase = ArrayList<FloatArray>()
    private val flakes = ArrayList<Int>()
    private val flakeState = ArrayList<FloatArray>()
    private var time = 0f

    init {
        val stone = materials.stone(engine, floatArrayOf(0.30f, 0.29f, 0.28f))
        val lane = materials.stone(engine, floatArrayOf(0.52f, 0.44f, 0.30f))
        val pillar = materials.stone(engine, floatArrayOf(0.42f, 0.40f, 0.38f))
        val fire = materials.createStandard(engine, floatArrayOf(1f, 0.56f, 0.14f), 0f, 0.30f)
        val backdrop = materials.createStandard(engine, floatArrayOf(0.07f, 0.08f, 0.13f), 0f, 1f)
        val snow = materials.createStandard(engine, floatArrayOf(0.92f, 0.95f, 1f), 0f, 0.55f)

        addPart(library.box(), stone, 0f, -0.18f, 0f, 14f, 0.36f, 14f)
        addPart(library.box(), lane, 0f, 0.01f, -2.0f, 2.4f, 0.04f, 9f)
        addPart(library.box(), lane, 0f, 0.01f, 2.0f, 2.4f, 0.04f, 9f)
        addPart(library.cylinder(20), stone, 0f, 0.02f, 0f, 5.2f, 0.10f, 5.2f)

        for (x in floatArrayOf(-6f, 6f)) {
            for (z in floatArrayOf(-4f, 0f, 4f)) {
                addPart(library.cylinder(16), pillar, x, 1.5f, z, 0.30f, 3f, 0.30f)
                addPart(library.box(), pillar, x, 3.05f, z, 0.80f, 0.14f, 0.80f)
                torchParts.add(addPart(library.sphere(14, 10), fire, x, 3.30f, z, 0.16f, 0.22f, 0.16f))
                torchBase.add(floatArrayOf(x, 3.30f, z))
            }
        }
        addPart(library.box(), backdrop, 0f, 3f, -8f, 14f, 6f, 0.2f)

        repeat(28) { index ->
            val fx = ((index * 137) % 100) / 100f * 12f - 6f
            val fz = ((index * 61) % 100) / 100f * 12f - 6f
            val fy = ((index * 53) % 100) / 100f * 5f + 1f
            val flake = addPart(library.sphere(8, 6), snow, fx, fy, fz, 0.035f, 0.035f, 0.035f)
            flakes.add(flake)
            flakeState.add(floatArrayOf(fx, fy, fz))
        }
    }

    override fun update(dt: Float) {
        time += dt
        for (i in torchParts.indices) {
            val s = 0.88f + 0.18f * sin(time * 6f + i * 1.3f)
            val base = torchBase[i]
            setPartTransform(
                torchParts[i],
                base[0], base[1], base[2],
                s * 0.16f, s * 0.24f, s * 0.16f
            )
        }
        for (i in flakes.indices) {
            val state = flakeState[i]
            state[1] -= dt * (0.35f + (i % 5) * 0.06f)
            state[0] += dt * 0.10f * sin(time * 0.7f + i)
            if (state[1] < 0.05f) {
                state[1] = 5.6f
            }
            setPartTransform(
                flakes[i],
                state[0], state[1], state[2],
                0.035f, 0.035f, 0.035f
            )
        }
    }
}

/**
 * Сцена боя: герой, монстр и арена. Корневые entity нужно добавить
 * в FilamentEngine: addEntity(hero.entity), addEntity(arena.entity),
 * addEntity(monster.entity).
 */
class ProceduralScene(private val engine: Engine) {
    val hero: Actor3D = Actor3D(engine, FilamentMaterials)
    var monster: Monster3D? = null
        private set
    val arena: Arena3D = Arena3D(engine, FilamentMaterials)

    fun setMonster(monsterId: String) {
        monster?.destroy()
        monster = Monster3D(engine, monsterId, FilamentMaterials)
    }

    fun attack() {
        hero.setPose(Pose3D.ATTACK, 0f)
    }

    fun heroHurt() {
        hero.setPose(Pose3D.HURT, 0f)
    }

    fun heroBlock() {
        hero.setPose(Pose3D.BLOCK, 0f)
    }

    fun monsterHurt() {
        monster?.hurt()
    }

    fun monsterDie() {
        monster?.die()
    }

    fun update(dt: Float) {
        hero.update(dt)
        arena.update(dt)
        monster?.update(dt)
    }

    fun destroy() {
        hero.destroy()
        monster?.destroy()
        arena.destroy()
        monster = null
    }
}
