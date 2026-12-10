package com.mathblade.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.mathblade.core.CombatAnimationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Спрайтовые персонажи вместо нарисованных примитивов.
 *
 * Все PNG сохранены без альфа-канала: фон белый. Он вырезается при
 * загрузке по светлоте и насыщенности пикселя, результат кешируется по id
 * ресурса. При декодировании сразу берётся inSampleSize до 640 px по
 * длинной стороне: исходники до 1600×1600 и 4 МБ.
 *
 * Поверх спрайта рисуются слои внешности из [HeroAppearance]:
 *  - аура амулета и свечение серии — под фигурой;
 *  - тонирование силуэта цветом доспеха и металлический блик;
 *  - вспышка стихии клинка в момент удара;
 *  - знак ранга над фигурой.
 */
internal object SpriteCache {

    private const val MAX_SIDE = 640

    private val cache = HashMap<Int, ImageBitmap?>()
    private val lock = Any()

    fun get(context: Context, resId: Int): ImageBitmap? {
        if (resId == 0) return null
        synchronized(lock) { cache[resId]?.let { return it } }
        val loaded = runCatching { load(context, resId) }.getOrNull()
        synchronized(lock) { cache[resId] = loaded }
        return loaded
    }

    private fun load(context: Context, resId: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(context.resources, resId, options) ?: return null
        val width = decoded.width
        val height = decoded.height
        if (width <= 0 || height <= 0) {
            decoded.recycle()
            return null
        }

        val pixels = IntArray(width * height)
        decoded.getPixels(pixels, 0, width, 0, 0, width, height)
        cutWhiteBackground(pixels)

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        decoded.recycle()
        return result.asImageBitmap()
    }

    /**
     * Три порога вместо одного: чистый белый вырезается полностью, почти
     * белый с низкой насыщенностью становится полупрозрачным, остальное
     * остаётся как есть. Так кромка не рвётся, а светлые блики на самом
     * персонаже не превращаются в дырки.
     */
    private fun cutWhiteBackground(pixels: IntArray) {
        for (index in pixels.indices) {
            val color = pixels[index]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            val darkest = min(r, min(g, b))
            val brightest = max(r, max(g, b))
            val saturation = brightest - darkest

            val alpha = when {
                darkest >= 246 && saturation <= 18 -> 0
                darkest >= 220 && saturation <= 24 -> ((246 - darkest) * 255) / 26
                darkest >= 200 && saturation <= 12 -> ((246 - darkest) * 255) / 46
                else -> 255
            }
            if (alpha < 255) {
                pixels[index] = (color and 0x00FFFFFF) or (alpha shl 24)
            }
        }
    }
}

/** Куда в сцене ставится фигура. */
enum class SpriteAnchor { LEFT, RIGHT, CENTER }

/**
 * Фигура из PNG с анимацией и слоями внешности.
 *
 * [appearance] задаёт цвет доспеха, стихию клинка и ауру. Если он равен
 * null (монстр), рисуется чистый спрайт.
 */
@Composable
fun SpriteActor(
    resId: Int,
    modifier: Modifier = Modifier,
    animation: CombatAnimationState = CombatAnimationState.IDLE,
    heightFraction: Float = 0.46f,
    maxWidthFraction: Float = 0.38f,
    anchor: SpriteAnchor = SpriteAnchor.LEFT,
    facingRight: Boolean = true,
    groundFraction: Float = 0.80f,
    hurt: Boolean = false,
    dying: Boolean = false,
    auraColor: Color? = null,
    appearance: HeroAppearance? = null
) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(initialValue = null, resId, context) {
        value = withContext(Dispatchers.Default) { SpriteCache.get(context, resId) }
    }

    val idle = rememberInfiniteTransition(label = "sprite-idle")
    val idlePhase by idle.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sprite-idle-phase"
    )

    val attack = remember { Animatable(0f) }
    val hurtAnim = remember { Animatable(0f) }
    val dieAnim = remember { Animatable(0f) }

    LaunchedEffect(animation) {
        when (animation) {
            CombatAnimationState.HERO_ATTACK -> {
                attack.snapTo(0f)
                attack.animateTo(1f, tween(460, easing = LinearEasing))
            }
            CombatAnimationState.HERO_HURT -> {
                hurtAnim.snapTo(1f)
                hurtAnim.animateTo(0f, tween(380, easing = EaseOut))
            }
            else -> {
                attack.snapTo(0f)
            }
        }
    }

    LaunchedEffect(hurt) {
        if (hurt) {
            hurtAnim.snapTo(1f)
            hurtAnim.animateTo(0f, tween(360, easing = EaseOut))
        }
    }

    LaunchedEffect(dying) {
        if (dying) {
            dieAnim.snapTo(0f)
            delay(160)
            dieAnim.animateTo(1f, tween(520, easing = EaseIn))
        } else {
            dieAnim.snapTo(0f)
        }
    }

    Canvas(modifier) {
        val sprite = image ?: return@Canvas
        if (size.width <= 1f || size.height <= 1f) return@Canvas

        val aspect = sprite.width.toFloat() / sprite.height.toFloat()
        var targetHeight = size.height * heightFraction
        var drawWidth = targetHeight * aspect
        val maxWidth = size.width * maxWidthFraction
        if (drawWidth > maxWidth) {
            drawWidth = maxWidth
            targetHeight = if (aspect > 0f) drawWidth / aspect else targetHeight
        }
        if (drawWidth < 1f || targetHeight < 1f) return@Canvas

        val attackSwing = sin(attack.value * PI).toFloat()
        val hurtValue = hurtAnim.value
        val deathValue = dieAnim.value
        val direction = if (facingRight) 1f else -1f

        val baseX = when (anchor) {
            SpriteAnchor.LEFT -> size.width * 0.28f
            SpriteAnchor.RIGHT -> size.width * 0.72f
            SpriteAnchor.CENTER -> size.width * 0.50f
        }
        val groundY = size.height * groundFraction
        val breath = sin(idlePhase) * targetHeight * 0.006f
        val lunge = attackSwing * drawWidth * 0.18f * direction
        val recoil = -hurtValue * drawWidth * 0.10f * direction
        val tilt = attackSwing * 6f * direction -
            hurtValue * 8f * direction +
            deathValue * 24f * direction

        val drawnHeight = targetHeight * (1f - deathValue * 0.18f)
        val left = baseX - drawWidth / 2f + lunge + recoil
        val top = groundY - drawnHeight + breath + deathValue * targetHeight * 0.16f
        val alpha = (1f - deathValue * 0.9f).coerceIn(0f, 1f)

        // ---- аура под фигурой: амулет, ранг, серия, фазы монстра ----
        val amuletAura = appearance?.amuletAura
        val streakGlow = appearance?.streakGlow ?: 0f
        if (auraColor != null || amuletAura != null || streakGlow > 0f) {
            val auraRadius = drawWidth * 0.85f
            val baseColor = amuletAura ?: auraColor ?: GameColors.gold
            val auraAlpha = 0.26f + 0.22f * streakGlow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(baseColor.copy(alpha = auraAlpha), Color.Transparent),
                    center = Offset(baseX, groundY - drawnHeight * 0.55f),
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = Offset(baseX, groundY - drawnHeight * 0.55f)
            )
        }

        // Контактная тень.
        drawOval(
            color = Color.Black.copy(alpha = 0.34f * (1f - deathValue * 0.7f)),
            topLeft = Offset(baseX - drawWidth * 0.30f, groundY - targetHeight * 0.018f),
            size = Size(drawWidth * 0.60f, targetHeight * 0.045f)
        )

        // ---- вспышка стихии клинка в момент удара: под фигурой, но яркая ----
        val element = appearance?.element
        if (element != null && element == BladeElement.FIRE || element == BladeElement.ICE || element == BladeElement.ARCANE) {
            if (attackSwing > 0.18f) {
                val sparkColor = element!!.spark
                val sparkRadius = drawWidth * (0.30f + 0.45f * attackSwing)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            sparkColor.copy(alpha = 0.55f * attackSwing),
                            Spark(color = sparkColor, attackSwing)
                        ),
                        center = Offset(baseX + direction * drawWidth * 0.32f, groundY - drawnHeight * 0.52f),
                        radius = sparkRadius
                    ),
                    radius = sparkRadius,
                    center = Offset(baseX + direction * drawWidth * 0.32f, groundY - drawnHeight * 0.52f)
                )
            }
        }

        val pivot = Offset(baseX + lunge + recoil, groundY)
        val mirror = if (facingRight) 1f else -1f

        rotate(degrees = tilt, pivot = pivot) {
            scale(scaleX = mirror, scaleY = 1f, pivot = pivot) {
                drawImage(
                    image = sprite,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(sprite.width, sprite.height),
                    dstOffset = IntOffset(left.toInt(), top.toInt()),
                    dstSize = IntSize(
                        drawWidth.toInt().coerceAtLeast(1),
                        drawnHeight.toInt().coerceAtLeast(1)
                    ),
                    alpha = alpha,
                    filterQuality = FilterQuality.Medium
                )

                // Тонирование доспеха: цвет ложится только по силуэту.
                if (appearance != null) {
                    drawImage(
                        image = sprite,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(sprite.width, sprite.height),
                        dstOffset = IntOffset(left.toInt(), top.toInt()),
                        dstSize = IntSize(
                            drawWidth.toInt().coerceAtLeast(1),
                            drawnHeight.toInt().coerceAtLeast(1)
                        ),
                        alpha = 0.20f * alpha,
                        colorFilter = ColorFilter.tint(appearance.armorTint, BlendMode.SrcAtop),
                        filterQuality = FilterQuality.Medium
                    )
                    // Кольчуга и кожа дают металлический отблеск.
                    if (appearance.plate > 0) {
                        drawImage(
                            image = sprite,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(sprite.width, sprite.height),
                            dstOffset = IntOffset(left.toInt(), top.toInt()),
                            dstSize = IntSize(
                                drawWidth.toInt().coerceAtLeast(1),
                                drawnHeight.toInt().coerceAtLeast(1)
                            ),
                            alpha = (0.10f + 0.06f * appearance.plate) * alpha,
                            colorFilter = ColorFilter.tint(Color.White, BlendMode.SrcAtop),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                }

                // Вспышка урона: тёплый силуэт.
                if (hurtValue > 0.01f) {
                    drawImage(
                        image = sprite,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(sprite.width, sprite.height),
                        dstOffset = IntOffset(left.toInt(), top.toInt()),
                        dstSize = IntSize(
                            drawWidth.toInt().coerceAtLeast(1),
                            drawnHeight.toInt().coerceAtLeast(1)
                        ),
                        alpha = hurtValue * 0.55f * alpha,
                        colorFilter = ColorFilter.tint(Color(0xFFFF6B4A), BlendMode.SrcAtop),
                        filterQuality = FilterQuality.Medium
                    )
                }
            }
        }

        // ---- знак ранга: корона над фигурой ----
        if (appearance?.rankCrown == true) {
            val crownX = baseX + lunge + recoil
            val crownY = top - targetHeight * 0.02f
            val cw = drawWidth * 0.16f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(GameColors.gold.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(crownX, crownY),
                    radius = cw
                ),
                radius = cw,
                center = Offset(crownX, crownY)
            )
            // Три зубца короны рисуются линиями: без отдельной геометрии.
            drawLine(
                color = GameColors.gold,
                start = Offset(crownX - cw * 0.5f, crownY + cw * 0.3f),
                end = Offset(crownX + cw * 0.5f, crownY + cw * 0.3f),
                strokeWidth = cw * 0.22f
            )
            for (peak in listOf(-0.4f, 0f, 0.4f)) {
                drawLine(
                    color = GameColors.gold,
                    start = Offset(crownX + cw * peak, crownY + cw * 0.3f),
                    end = Offset(crownX + cw * peak * 1.2f, crownY - cw * 0.45f),
                    strokeWidth = cw * 0.18f
                )
            }
        }
    }
}

/** Прозрачный «хвост» радиального градиента стихии. */
private fun Spark(color: Color, amount: Float): Color =
    color.copy(alpha = 0.10f * amount)
