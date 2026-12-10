package com.mathblade.app

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as PathStroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.mathblade.core.Encounter
import com.mathblade.core.Gear
import com.mathblade.core.Loadout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Wing = Color(0xFF22304A)
private val WingLit = Color(0xFF455776)
private val Deep = Color(0xFF0D1527)
private val Stone = Color(0xFF394657)
private val StoneLit = Color(0xFF64778D)
private val Ground = Color(0xFF142526)

@Composable
internal fun World(
    modifier: Modifier,
    phase: Int,
    effect: () -> Float,
    success: Boolean,
    defeated: Boolean,
    gear: Loadout,
    enemy: Encounter,
    portrait: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "embers")
    val time by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Reverse), label = "drift"
    )
    val frame = RoundedCornerShape(19.dp)
    Canvas(modifier.clip(frame).border(1.dp, Stroke, frame)) {
        val xScale = size.width / 360f
        val yScale = size.height / 226f
        val t = time
        val impact = effect()
        withTransform({ scale(xScale, yScale, Offset.Zero) }) {
            backdrop(t)
            if (portrait) {
                drawCircle(
                    Brush.radialGradient(listOf(Mint.copy(alpha = .21f), Color.Transparent), Offset(179f, 115f), 101f),
                    radius = 101f, center = Offset(179f, 115f)
                )
                withTransform({ translate(83f, -23f); scale(1.48f, 1.48f, Offset(87f, 141f)) }) {
                    champion(0f, true, false, gear)
                }
            } else {
                champion(impact, success, defeated, gear)
                withTransform({ scale(1f + enemy.ordinal * .065f, 1f + enemy.ordinal * .065f, Offset(254f, 178f)) }) {
                    guardian(phase, t, impact, success, defeated, enemy)
                }
            }
            if (impact > 0.02f) slashes(impact, success)
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Deep.copy(alpha = .94f), startY = 194f, endY = 226f),
                topLeft = Offset(0f, 194f), size = Size(360f, 32f))
        }
    }
}

private fun DrawScope.polygon(color: Color, vararg xy: Float) {
    if (xy.size < 6) return
    drawPath(Path().apply {
        moveTo(xy[0], xy[1])
        for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
        close()
    }, color)
}

private fun DrawScope.backdrop(t: Float) {
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF10172E), Color(0xFF29395B), Color(0xFF226066)), endY = 216f),
        size = Size(360f, 226f)
    )
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF56DBB4).copy(alpha = .45f), Color.Transparent), Offset(238f, 76f), 99f),
        radius = 101f, center = Offset(238f, 76f)
    )
    drawCircle(Color(0xFFC6FFE1), 21f, Offset(239f, 69f))
    drawCircle(Color(0xFF284956), 20f, Offset(247f, 63f))
    for (i in 0..47) {
        val x = ((i * 73 + 19) % 356 + 2).toFloat()
        val y = ((i * 43 + 11) % 139 + 7).toFloat()
        val a = .16f + .38f * sin(i * 5.3f + t * 2.8f).let { (it + 1f) / 2f }
        drawCircle(if (i % 5 == 0) Gold.copy(alpha = a) else Mint.copy(alpha = a), if (i % 8 == 0) 1.15f else .65f,
            Offset(x, y - t * (i % 4)))
    }
    polygon(Color(0xFF253E59), 0f, 164f, 45f, 126f, 77f, 137f, 118f, 91f, 147f, 122f,
        175f, 121f, 212f, 154f, 271f, 115f, 322f, 137f, 360f, 109f, 360f, 226f, 0f, 226f)
    polygon(Color(0xFF1D314A), 0f, 162f, 61f, 156f, 101f, 135f, 142f, 164f, 172f, 162f,
        224f, 175f, 270f, 156f, 329f, 159f, 360f, 140f, 360f, 226f, 0f, 226f)
    for (i in 0..4) {
        val x = (i * 84 + 14).toFloat()
        val y = 114f + (i * 17 % 36)
        polygon(Color(0xFF182039), x-9,y+8,x-3,y,x+12,y+4,x+9,188f,x-8,188f)
        drawLine(Wing, Offset(x-2,y+7), Offset(x-3,164f), 1.2f)
    }
    polygon(Ground, 0f, 190f, 84f, 172f, 151f, 182f, 202f, 177f, 283f, 174f, 360f, 186f, 360f, 226f, 0f, 226f)
    drawOval(Color(0xFF3B8A7B).copy(alpha=.36f), Offset(68f, 165f), Size(236f, 42f), style = PathStroke(1.2f))
    drawOval(Color(0xFF3B8A7B).copy(alpha=.22f), Offset(96f, 172f), Size(183f, 27f), style = PathStroke(1f))
    for (i in 0..15) {
        val dx = (i*41 % 346).toFloat()
        val dy = (188 + i*13 % 34).toFloat()
        drawLine(Color(0xFF35635E).copy(alpha = .65f), Offset(dx,dy), Offset(dx+6+(i%5),dy-2), 1f)
    }
}

private fun DrawScope.champion(impact: Float, success: Boolean, defeated: Boolean, gear: Loadout) {
    val x = if (success) impact * 16f else -impact * 8f
    drawOval(Deep.copy(alpha=.65f), Offset(50f+x, 178f), Size(59f, 13f))
    withTransform({ translate(x, 0f) }) {
        polygon(Color(0xFF572E58), 78f,109f,64f,119f,57f,152f,39f,176f,77f,166f,92f,132f)
        polygon(Color(0xFF936079), 69f,121f,61f,145f,44f,171f,63f,153f,79f,122f)
        polygon(Deep, 77f,148f,98f,147f,98f,164f,107f,183f,96f,184f,88f,169f,81f,177f,69f,183f,66f,177f)
        polygon(Wing, 74f,117f,96f,107f,105f,118f,100f,143f,106f,154f,83f,156f,69f,147f)
        polygon(WingLit, 71f,120f,80f,112f,97f,119f,92f,129f,82f,132f)
        polygon(StoneLit, 84f,92f,96f,90f,107f,100f,106f,112f,96f,118f,83f,110f)
        polygon(Wing, 82f,91f,98f,87f,107f,99f,102f,104f,85f,104f)
        drawLine(Mint, Offset(96f,104f), Offset(104f,102f), 1.4f, StrokeCap.Round)
        polygon(WingLit, 96f,118f,107f,117f,122f,129f,127f,126f,133f,135f,121f,141f,109f,134f)
        if (gear.armor != Gear.CLOTH) {
            val alloy = if (gear.armor == Gear.PLATE) Color(0xFFBD9E75) else Color(0xFF7F9CBB)
            polygon(alloy, 75f,117f,83f,113f,98f,122f,94f,145f,82f,149f,74f,141f)
            if (gear.armor == Gear.CHAIN) {
                for (i in 0..4) drawLine(Wing, Offset(78f,124f+i*4),Offset(92f,125f+i*4),1.3f)
            } else {
                polygon(Gold, 78f,122f,92f,124f,87f,143f)
                polygon(alloy, 77f,91f,99f,86f,108f,96f,101f,100f,85f,100f)
            }
        }
        val jewel = when (gear.charm) {
            Gear.AMBER -> Color(0xFFFFB764)
            Gear.MOON -> Color(0xFFC5A8FF)
            else -> Mint
        }
        drawLine(Gold, Offset(80f,118f), Offset(91f,132f), .8f)
        drawLine(Gold, Offset(91f,132f), Offset(98f,120f), .8f)
        drawCircle(jewel.copy(alpha=.32f), if (gear.charm == Gear.SEED) 3.2f else 6f, Offset(91f,132f))
        drawCircle(jewel, if (gear.charm == Gear.SEED) 1.7f else 3.3f, Offset(91f,132f))
        val bladeColor = if (defeated) Gold else when (gear.weapon) {
            Gear.IRON -> Color(0xFFAAD4FF)
            Gear.EMBER -> Color(0xFFFFAB6D)
            else -> Color(0xFFDFB179)
        }
        drawLine(bladeColor.copy(alpha=.33f), Offset(128f,134f), Offset(162f,100f), 7f, StrokeCap.Round)
        polygon(bladeColor, 130f,134f,132f,123f,163f,99f,148f,125f,135f,136f)
        drawLine(Ink, Offset(132f,132f), Offset(159f,105f), 1.1f, StrokeCap.Round)
        drawLine(Gold, Offset(126f,128f), Offset(138f,139f), 3f, StrokeCap.Round)
    }
}

private fun DrawScope.guardian(phase: Int, t: Float, hit: Float, success: Boolean, defeated: Boolean, enemy: Encounter) {
    val x = (if (success) hit * 10f else -hit * 17f)
    val color = when {
        defeated -> StoneLit
        enemy == Encounter.TITAN -> if (phase == 3) Gold else Color(0xFFFFB271)
        enemy == Encounter.SENTINEL -> if (phase == 3) Ember else Color(0xFFD590FF)
        phase == 3 -> Ember
        phase == 2 -> Gold
        else -> Mint
    }
    val slump = if (defeated) 17f else (t - .5f) * 2f
    drawOval(Deep.copy(alpha=.75f), Offset(204f+x, 171f), Size(113f, 22f))
    withTransform({ translate(x, slump); if (defeated) rotate(9f, Offset(251f, 154f)) }) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha=.25f),Color.Transparent), Offset(245f, 113f), 66f),
            radius=66f, center=Offset(245f,113f))
        polygon(Deep, 217f,135f,269f,138f,278f,169f,295f,177f,294f,185f,258f,185f,249f,157f,238f,158f,234f,183f,201f,183f,203f,173f,211f,169f)
        polygon(Stone, 217f,149f,237f,149f,233f,172f,222f,176f,209f,171f)
        polygon(Stone, 256f,146f,271f,152f,276f,174f,260f,176f)
        polygon(Deep, 204f,86f,222f,75f,270f,75f,288f,92f,277f,134f,258f,151f,227f,146f,211f,129f)
        polygon(Stone, 207f,91f,231f,79f,255f,80f,268f,96f,257f,137f,234f,143f,215f,125f)
        polygon(StoneLit, 213f,92f,231f,81f,248f,86f,237f,106f,218f,108f)
        polygon(Stone, 269f,75f,289f,81f,301f,96f,293f,112f,276f,109f,265f,95f)
        polygon(StoneLit, 267f,82f,286f,82f,297f,95f,276f,92f)
        polygon(Wing, 292f,112f,306f,112f,312f,139f,302f,154f,286f,145f,284f,130f)
        polygon(Wing, 202f,94f,213f,107f,208f,131f,198f,144f,183f,137f,182f,120f)
        polygon(StoneLit, 183f,120f,195f,100f,205f,103f,203f,122f,193f,132f)
        if (enemy != Encounter.WATCHER) {
            polygon(if (enemy == Encounter.TITAN) Color(0xFF925C4F) else WingLit,
                216f,86f,201f,67f,201f,85f,209f,110f)
            polygon(if (enemy == Encounter.TITAN) Color(0xFF925C4F) else WingLit,
                270f,82f,299f,67f,295f,89f,282f,104f)
        }
        polygon(Deep, 229f,56f,247f,53f,263f,60f,265f,78f,254f,93f,236f,91f,226f,80f)
        polygon(StoneLit, 230f,60f,244f,55f,257f,61f,259f,73f,246f,71f,231f,75f)
        val eye = if (defeated) color.copy(alpha=.28f) else color
        drawLine(eye, Offset(234f,77f), Offset(241f,78f), 2f, StrokeCap.Round)
        drawLine(eye, Offset(248f,78f), Offset(257f,75f), 2f, StrokeCap.Round)
        polygon(Deep, 244f,99f,258f,110f,248f,128f,232f,114f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha=.85f), Color.Transparent), Offset(246f, 113f), 16f),
            radius=16f, center=Offset(246f,113f))
        polygon(color, 245f,103f,253f,111f,247f,122f,238f,114f)
        polygon(Ink, 245f,106f,250f,111f,245f,117f,241f,113f)
        drawLine(color.copy(alpha=.8f), Offset(250f,126f), Offset(256f,131f), 1.3f)
        drawLine(color.copy(alpha=.8f), Offset(256f,131f), Offset(253f,141f), 1.3f)
    }
}

private fun DrawScope.slashes(f: Float, success: Boolean) {
    val color = (if (success) Mint else Ember).copy(alpha = (f * .95f).coerceIn(0f, 1f))
    val target = if (success) Offset(224f,111f) else Offset(110f,126f)
    drawArc(color, 198f, 115f, false, target-Offset(51f,55f), Size(102f,110f), style=PathStroke(2.6f))
    drawLine(color, target-Offset(29f,27f), target+Offset(35f,24f), 3.2f, StrokeCap.Round)
    for (i in 0..9) {
        val a = i * 2 * PI / 10
        val r = 65f - 43f * f
        drawCircle(color, 1.4f, target+Offset(r*cos(a).toFloat(),r*sin(a).toFloat()))
    }
}