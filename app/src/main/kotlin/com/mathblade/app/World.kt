package com.mathblade.app

import androidx.compose.animation.core.LinearEasing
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

private val abyss = Color(0xFF100F23)
private val rim = Color(0xFFC9FFEA)
private val copper = Color(0xFFFFC276)
private val teal = Color(0xFF6CF5CA)
private val crimson = Color(0xFFF9819F)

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
    val transition = rememberInfiniteTransition(label = "arena")
    val time by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7400, easing = LinearEasing), RepeatMode.Restart),
        label = "ambient",
    )
    val frame = RoundedCornerShape(19.dp)
    Canvas(modifier.clip(frame).border(1.dp, Color(0xFF50445F), frame)) {
        val xScale = size.width / 420f
        val yScale = size.height / 202f
        val t = time * (2f * PI.toFloat())
        val impulse = if (portrait) 0f else effect().coerceIn(0f, 1f)
        val attack = if (success) impulse else 0f
        val counter = if (success) 0f else impulse
        val isKo = defeated && !portrait
        val aura = if (portrait) teal else when (enemy.ordinal) {
            0 -> teal
            1 -> Color(0xFFF1A4FF)
            2 -> Color(0xFFFF976F)
            3 -> Color(0xFFF1D293)
            else -> Color(0xFF9ACDFF)
        }
        withTransform({ scale(xScale, yScale, Offset.Zero) }) {
            vault(t, aura)
            val heroX = if (portrait) 209f else 111f + attack * 29f - counter * 15f
            val enemyX = 297f + attack * 16f - counter * 29f
            footprint(heroX - 2f, 164f, if (portrait) 61f else 43f, teal)
            if (!portrait) footprint(enemyX, 164f, if (enemy.ordinal == 2) 76f else 58f, aura)
            val heroIdle = sin(t * 3f) * 1.9f
            withTransform({
                translate(heroX, if (portrait) 166f else 163f)
                if (portrait) scale(1.13f, 1.13f, Offset.Zero)
                rotate(10f * attack - 18f * counter, Offset(0f, -23f))
            }) {
                bladeKeeper(t, heroIdle, attack, counter, gear)
            }
            if (!portrait) {
                val lift = sin(t * 2f) * 4f + if (phase >= 3 && !isKo) sin(t * 9f) * 2f else 0f
                val active = if (isKo) aura.copy(alpha = .37f) else aura
                // The defeated silhouette sinks as the hit burst clears.
                val collapse = if (isKo) 1f - impulse * .57f else 0f
                withTransform({
                    translate(enemyX, 162f + collapse * 13f)
                    rotate(16f * collapse + attack * 9f - counter * 13f, Offset(0f, -37f))
                    scale(1f, 1f - collapse * .24f, Offset.Zero)
                }) {
                    when (enemy.ordinal) {
                        0 -> watcher(t, lift, counter, active, isKo)
                        1 -> sentinel(t, lift, counter, active, isKo)
                        2 -> titan(t, counter, active, isKo)
                        3 -> astral(t, lift, counter, active, isKo)
                        else -> archive(t, lift, counter, active, isKo)
                    }
                }
                if (phase >= 3 && !isKo) {
                    glimmer(Offset(enemyX, 93f), aura, 78f, .11f + sin(t * 6f) * .03f)
                }
                if (impulse > .012f) hitTrace(impulse, success, heroX, enemyX)
            }
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to abyss.copy(alpha=.68f), startY=181f, endY=202f),
                topLeft = Offset(0f,181f), size = Size(420f,21f))
        }
    }
}

private fun pathOf(xy: FloatArray) = Path().apply {
    moveTo(xy[0], xy[1])
    for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
    close()
}

private fun DrawScope.facet(color: Color, vararg xy: Float) = drawPath(pathOf(xy), color)

private fun DrawScope.metal(light: Color, shade: Color, top: Float, bottom: Float, vararg xy: Float) =
    drawPath(pathOf(xy), Brush.verticalGradient(listOf(light, shade), startY = top, endY = bottom))

private fun DrawScope.edge(color: Color, width: Float = 1f, vararg xy: Float) {
    for (i in 2 until xy.size step 2) {
        drawLine(color, Offset(xy[i-2], xy[i-1]), Offset(xy[i], xy[i+1]), width, StrokeCap.Round)
    }
}

private fun DrawScope.glimmer(at: Offset, tone: Color, radius: Float, strength: Float) {
    drawCircle(Brush.radialGradient(listOf(tone.copy(alpha = strength), tone.copy(alpha = 0f)), at, radius),
        radius, at)
}

private fun DrawScope.diamond(x: Float, y: Float, r: Float, h: Float, color: Color) {
    facet(color, x,y-h, x+r,y, x,y+h, x-r,y)
}

private fun DrawScope.vault(t: Float, aura: Color) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF14132D), Color(0xFF342850), Color(0xFF6A5269)), endY=142f),
        size = Size(420f,202f))
    glimmer(Offset(273f,60f), aura, 130f,.28f)
    glimmer(Offset(151f,67f), Color(0xFFFFA86F), 125f,.20f)
    val star = Offset(235f, 55f)
    drawCircle(Color(0xFFEADBB8), 23f, star)
    drawCircle(Color(0xFFB88C81), 19f, star+Offset(4f,-3f))
    for (i in 0..5) {
        drawOval(Color(0xFFFFE6B5).copy(alpha=.2f), star+Offset(-17f+i*5,-3f+i*2), Size(8f,3.8f))
    }
    facet(Color(0xFF514460), 0f,124f, 34f,94f, 50f,100f, 91f,52f, 112f,70f, 134f,96f, 151f,92f,
        181f,120f, 227f,119f, 264f,91f, 290f,110f, 331f,66f, 371f,115f, 420f,96f, 420f,151f,0f,151f)
    facet(Color(0xFF75607A), 69f,99f, 91f,52f, 112f,70f, 98f,67f, 98f,91f, 85f,78f)
    facet(Color(0xFF665575), 301f,116f, 331f,66f, 371f,115f, 337f,87f, 343f,107f, 326f,94f)
    facet(Color(0xFF322D47), 0f,122f, 27f,111f, 62f,117f, 92f,127f, 129f,113f, 205f,127f,
        259f,121f, 300f,125f, 362f,109f, 402f,121f, 420f,112f, 420f,157f, 0f,157f)
    for (i in 0..2) {
        val x = i * 58f + 134f
        facet(Color(0xFF252438), x,127f, x + 7f,92f, x + 27f,90f, x + 38f,120f, x + 33f,131f)
        edge(Color(0xFF7F6279),1.1f, x+6f,118f,x+12f,95f,x+24f,92f,x+32f,114f)
        facet(Color(0xFF553D4F), x+27f,91f,x+38f,120f,x+33f,132f,x+25f,123f)
    }
    metal(Color(0xFF343750),Color(0xFF1F262F),130f,202f,
        0f,140f, 65f,130f, 345f,129f,420f,138f, 420f,202f, 0f,202f)
    drawOval(Brush.verticalGradient(listOf(Color(0xFF72646E),Color(0xFF4D4960),Color(0xFF323145)),startY=127f,endY=185f),
        Offset(17f,131f),Size(387f,57f))
    drawOval(Color(0xFFB29081).copy(alpha=.65f),Offset(17f,131f),Size(387f,57f),style=PathStroke(1f))
    drawOval(aura.copy(alpha=.36f),Offset(29f,137f),Size(363f,45f),style=PathStroke(.8f))
    for (i in -5..5) {
        val x = 209f + i * 21f
        edge(Color(0xFF201E35).copy(alpha=.55f),.8f,x,133f,209f+i*42f,184f)
    }
    for (i in 0..3) {
        val y= 141f+i*(5f+i)
        edge(Color(0xFF3B374B),.8f,49f-i*8f,y,374f+i*8f,y)
    }
    for (i in 0..15) {
        val x=44f + 21.8f*i
        val yd=((x-210f)/166f)
        val y=177f-14f*yd*yd
        diamond(x,y,1.3f,1.9f,aura.copy(alpha=.62f + sin(t*2f+i)*.16f))
    }
    for (i in 0..40) {
        val x=(i*163 % 419).toFloat() + sin(t*(1+i%3)+i)*2.5f
        val y=(i*59 % 151).toFloat() + cos(t*(1+i%2)+i)*5f
        val light = ((sin(t * (1+i%2) + i) + 1f) * .23f + .11f)
        drawCircle(if (i%4==0) copper.copy(alpha=light) else Color(0xFFDCE6FF).copy(alpha=light),
            if (i%7==0) 1.25f else .58f, Offset(x,y))
    }
    // Closer thorn silhouettes frame the arena without covering the actors.
    for (i in 0..9) {
        val x = i * 2.8f
        facet(Color(0xFF211E33),x,188f,x+sin(t+i)*4f-2f,158f+i*1.6f,x+4f,189f)
        facet(Color(0xFF211E33),420f-x,190f,419f-x+sin(t+i)*3f,157f+i*1.6f,417f-x,192f)
    }
}

private fun DrawScope.footprint(x: Float, y: Float, half: Float, aura: Color) {
    drawOval(Color(0xFF1E1B30).copy(alpha=.72f),Offset(x-half,y-7f),Size(half*2f,15f))
    drawOval(abyss.copy(alpha=.45f),Offset(x-half*.67f,y-4f),Size(half*1.34f,8f))
    drawOval(aura.copy(alpha=.31f),Offset(x-half*.88f,y-5.5f),Size(half*1.76f,12f),style=PathStroke(.8f))
}

private fun DrawScope.bladeKeeper(t: Float, breathing: Float, attack: Float, counter: Float, gear: Loadout) {
    val coat = Color(0xFF255C59)
    val coatDark = Color(0xFF112A3F)
    val coatLight = Color(0xFF5EB6A1)
    val armor = when (gear.armor) {
        Gear.PLATE -> Color(0xFFF3B985)
        Gear.CHAIN -> Color(0xFFABC8DF)
        else -> Color(0xFF63B8AA)
    }
    val charm = when (gear.charm) {
        Gear.AMBER -> Color(0xFFFFAF62)
        Gear.MOON -> Color(0xFFD7B0FF)
        else -> teal
    }
    val capeTip = sin(t * 2f + 1.7f) * 6f - attack * 23f + counter * 11f
    // Receding leg, boot and the long sky-cloth cape.
    metal(coat,coatDark,-47f,-4f,-6f,-46f,12f,-40f,19f,-14f,29f,-6f,27f,-1f,9f,-2f,2f,-20f,-5f,-27f)
    edge(Color(0xFF4B86A1),1.2f,10f,-33f,16f,-17f,25f,-10f)
    val cape = Path().apply {
        moveTo(-23f,-91f+breathing); cubicTo(-39f,-79f,-38f,-45f,-62f+capeTip,-23f)
        quadraticTo(-44f+capeTip,-20f,-39f+capeTip,-4f)
        cubicTo(-23f+capeTip,-8f,-9f,-34f,-8f,-68f); close()
    }
    drawPath(cape,Brush.verticalGradient(listOf(Color(0xFF417D77),Color(0xFF233653),Color(0xFF403753)),startY=-91f,endY=-6f))
    edge(copper.copy(alpha=.65f),1.1f,-25f,-83f,-32f,-58f,-45f+capeTip,-26f,-58f+capeTip,-23f)
    facet(Color(0xFF5DAEA5).copy(alpha=.45f),-29f,-86f,-17f,-74f,-29f,-48f,-47f+capeTip,-22f,-38f+capeTip,-21f)
    metal(Color(0xFF376E70),Color(0xFF132633),-44f,-2f,-18f,-46f,0f,-40f,-5f,-20f,-12f,-8f,-6f,-2f,-29f,-1f,-30f,-7f,-21f,-14f)
    facet(Color(0xFF80A7A2),-17f,-19f,-12f,-20f,-18f,-10f,-26f,-6f,-27f,-9f)
    edge(copper,1f,-28f,-5f,-17f,-4f,-10f,-4f)
    withTransform({ translate(0f,breathing) }) {
        metal(coatLight,coatDark,-84f,-44f,-24f,-84f,1f,-91f,17f,-78f,12f,-57f,3f,-47f,-4f,-43f,-24f,-49f,-27f,-61f)
        facet(coatDark,-25f,-84f,-14f,-66f,-19f,-55f,-28f,-63f)
        facet(Color(0xFF254654),-12f,-54f,5f,-62f,12f,-73f,9f,-54f,3f,-47f,-4f,-47f)
        if (gear.armor == Gear.CHAIN) {
            for (row in 0..5) for (col in 0..3) {
                val x = -17f + col * 4.7f + (row%2)*2f
                val y = -76f + row*3.65f
                drawOval(armor.copy(alpha=.76f),Offset(x,y),Size(4.5f,3.3f),style=PathStroke(.75f))
            }
        }
        if (gear.armor == Gear.PLATE) {
            metal(armor,Color(0xFF745152),-83f,-52f,-21f,-80f,-5f,-88f,11f,-77f,8f,-59f,-7f,-53f,-17f,-59f)
            facet(Color(0xFFFAE3AE),-18f,-77f,-5f,-83f,6f,-76f,-8f,-72f)
            edge(copper,1f,-15f,-73f,-7f,-63f,4f,-72f)
        }
        edge(Color(0xFF221C28),5.5f,-25f,-50f,-6f,-45f,8f,-50f)
        edge(copper,.9f,-25f,-51f,-6f,-46f,8f,-51f)
        diamond(-7f,-46f,4.2f,3.1f,copper)
        edge(copper,.9f,-17f,-81f,-7f,-67f,4f,-81f)
        glimmer(Offset(-7f,-68f),charm,12f,.44f)
        diamond(-7f,-68f,3.7f,4.7f,charm)
        // Sculpted cowl and a sliver of face beneath the brow.
        metal(Color(0xFF81DCC5),Color(0xFF243E51),-124f,-82f,-31f,-105f,-21f,-116f,-8f,-130f,12f,-125f,
            23f,-115f,20f,-99f,13f,-90f,-1f,-83f,-17f,-87f,-27f,-93f)
        facet(Color(0xFF112839),-19f,-101f,-13f,-114f,5f,-121f,18f,-114f,17f,-101f,11f,-94f,-1f,-91f,-12f,-94f)
        metal(Color(0xFFFFD397),Color(0xFF9A5E59),-119f,-95f,-6f,-112f,8f,-118f,16f,-114f,15f,-108f,21f,-105f,
            14f,-101f,13f,-96f,5f,-95f,-3f,-100f)
        facet(Color(0xFFE7A575),4f,-109f,14f,-110f,12f,-102f,20f,-105f,15f,-99f,7f,-99f)
        edge(abyss,1.9f,5f,-109f,13f,-110f)
        edge(rim,.9f,10f,-108f,13f,-109f)
        edge(copper,1.15f,-24f,-101f,-18f,-116f,-6f,-128f,9f,-123f,20f,-116f)
        edge(coatLight,1.4f,-21f,-95f,-11f,-91f,-3f,-92f)
        // Shoulder and independently posed sword arm.
        withTransform({ rotate(-64f * attack + 27f * counter, Offset(7f,-80f)) }) {
            metal(armor,coatDark,-86f,-68f,2f,-83f,12f,-87f,22f,-79f,20f,-73f,12f,-72f,6f,-67f)
            edge(rim.copy(alpha=.78f),1.1f,3f,-83f,12f,-85f,20f,-79f)
            metal(coatLight,coatDark,-79f,-53f,17f,-78f,23f,-76f,24f,-65f,34f,-63f,37f,-57f,32f,-53f,
                18f,-57f,14f,-64f)
            facet(armor,23f,-65f,33f,-64f,37f,-58f,32f,-54f,24f,-58f)
            drawCircle(Color(0xFF8F5A51),4.4f,Offset(37f,-59f))
            withTransform({ rotate(41f * attack - 13f * counter, Offset(36f,-59f)) }) {
                blade(gear.weapon)
            }
        }
    }
}

private fun DrawScope.blade(weapon: Gear) {
    val (lit, mid, dark) = when (weapon) {
        Gear.IRON -> Triple(Color(0xFFE6F5FF), Color(0xFF8FACDF), Color(0xFF536492))
        Gear.EMBER -> Triple(Color(0xFFFFF7BB), Color(0xFFFF9B6F), Color(0xFFA33F64))
        else -> Triple(Color(0xFFFFD5A2), Color(0xFFB78C6D), Color(0xFF6E4A5E))
    }
    if (weapon == Gear.EMBER) glimmer(Offset(63f,-80f),mid,35f,.48f)
    edge(Color(0xFF3B263D),4.2f,31f,-54f,44f,-64f)
    metal(lit,mid,-97f,-61f,41f,-63f,45f,-71f,70f,-91f,83f,-101f,78f,-85f,49f,-60f)
    facet(dark,46f,-65f,83f,-101f,78f,-85f,49f,-60f)
    edge(lit,1f,43f,-64f,68f,-85f,82f,-100f)
    edge(copper,3.1f,38f,-70f,41f,-67f,48f,-59f,51f,-57f)
    diamond(30f,-53f,2.4f,2.4f,copper)
}

private fun DrawScope.watcher(t: Float, lift: Float, rage: Float, color: Color, ko: Boolean) {
    // A living jewel behind a carved owl mask, suspended on split wing blades.
    val wing = if (ko) 24f else -9f + 12f*sin(t*3f) - 36f*rage
    withTransform({ translate(-rage*13f,-8f+if (ko) 20f else lift+3f*rage) }) {
        glimmer(Offset(0f,-52f),color,69f,.25f)
        for (dir in listOf(-1f, 1f)) {
            withTransform({ scale(dir,1f,Offset.Zero); rotate(wing,Offset(16f,-57f)) }) {
                metal(Color(0xFF59827E),Color(0xFF25273B),-93f,-25f,15f,-64f,31f,-73f,55f,-90f,65f,-82f,
                    57f,-53f,38f,-33f,20f,-25f,25f,-46f,14f,-43f)
                facet(Color(0xFF90BAB0),17f,-62f,57f,-88f,47f,-64f,26f,-58f)
                facet(Color(0xFF1E3545),23f,-46f,43f,-55f,51f,-60f,40f,-40f,22f,-29f)
                edge(color,.9f,58f,-86f,45f,-62f,26f,-55f,35f,-42f)
                diamond(52f,-69f,2.4f,3.8f,color)
            }
        }
        metal(Color(0xFFCEAD91),Color(0xFF453A61),-99f,-23f,0f,-103f,26f,-85f,33f,-64f,23f,-45f,0f,-24f,
            -21f,-48f,-33f,-71f,-24f,-88f)
        facet(Color(0xFFEACBA2),0f,-103f,26f,-85f,16f,-74f,0f,-82f,-14f,-74f,-24f,-88f)
        facet(Color(0xFF293045),-20f,-71f,-12f,-81f,1f,-73f,14f,-81f,23f,-72f,17f,-56f,0f,-43f,-18f,-57f)
        edge(copper,1.3f,-28f,-72f,-19f,-53f,0f,-27f,21f,-48f,29f,-66f)
        diamond(1f,-74f,6f,12f,Color(0xFFE5AB82))
        val blink = if (!ko && sin(t*2f) > .985f) .32f else .91f
        glimmer(Offset(-10f,-66f),color,15f,.64f*blink)
        glimmer(Offset(12f,-66f),color,15f,.64f*blink)
        edge(color,2.6f*blink,-17f,-66f,-10f,-62f,-6f,-64f)
        edge(color,2.6f*blink,7f,-64f,11f,-63f,18f,-69f)
        if (!ko) diamond(0f,-18f,4f+rage*3f,7f+rage*3f,color)
    }
}

private fun DrawScope.sentinel(t: Float, lift: Float, rage: Float, color: Color, ko: Boolean) {
    // The sentinel has a hollow face, ragged spectral robe and a hinged scythe arm.
    val x = sin(t*2f)*3f
    withTransform({ translate(0f,if (ko) 7f else lift*.64f) }) {
        glimmer(Offset(-9f,-70f),color,77f,.3f)
        val cloth = Path().apply {
            moveTo(-31f,-91f); cubicTo(-49f,-62f,-29f,-33f,-52f+x,-2f)
            lineTo(-34f+x,-6f); lineTo(-30f,-17f); lineTo(-19f+x,-1f)
            lineTo(-8f,-15f); lineTo(2f,-1f); lineTo(15f,-18f)
            lineTo(26f+x,-7f); cubicTo(22f,-37f,38f,-67f,27f,-88f); close()
        }
        drawPath(cloth, Brush.verticalGradient(listOf(Color(0xFFAA7CB7),Color(0xFF59476E),Color(0xFF26233D)),startY=-90f,endY=0f))
        facet(Color(0xFF372E4D),-32f,-73f,-19f,-58f,-21f,-30f,-40f+x,-8f,-33f,-37f)
        facet(Color(0xFF493351),23f,-74f,30f,-53f,22f,-32f,23f+x,-11f,8f,-23f,18f,-43f)
        edge(color.copy(alpha=.6f),1.2f,-27f,-80f,-30f,-47f,-34f,-24f,-44f+x,-5f)
        edge(color.copy(alpha=.5f),1.2f,25f,-75f,22f,-50f,20f,-31f,25f+x,-12f)
        metal(Color(0xFFE3AEDE),Color(0xFF514460),-135f,-72f,-43f,-91f,-32f,-113f,-13f,-133f,20f,-122f,
            35f,-103f,26f,-77f,3f,-84f,-15f,-72f)
        facet(abyss,-26f,-102f,-14f,-118f,6f,-124f,20f,-110f,20f,-93f,8f,-84f,-12f,-87f)
        facet(Color(0xFFAD92B3),-29f,-100f,-30f,-115f,-13f,-131f,4f,-124f,-15f,-119f)
        edge(Color(0xFFFFDBDB),1f,-39f,-92f,-31f,-112f,-13f,-130f,16f,-120f)
        val eye = Offset(-13f,-102f)
        glimmer(eye,color,15f,.72f)
        edge(color,2.2f,-21f,-101f,-13f,-98f,-6f,-101f)
        edge(color,1.7f,3f,-100f,9f,-101f,13f,-104f)
        diamond(-4f,-71f,6f,8f,Color(0xFFE8B880))
        diamond(-4f,-71f,3.6f,4.5f,color)
        withTransform({ rotate(-66f*rage+if (ko) 26f else sin(t*2f)*4f,Offset(25f,-73f)) }) {
            metal(Color(0xFFA477A3),Color(0xFF524463),-84f,-51f,17f,-81f,29f,-80f,45f,-72f,54f,-65f,
                50f,-57f,40f,-61f,22f,-64f)
            edge(Color(0xFF442E47),5f,56f,-5f,57f,-111f)
            edge(copper,1f,57f,-6f,58f,-110f)
            metal(Color(0xFFF9E6FC),Color(0xFF8668A6),-126f,-95f,58f,-123f,84f,-129f,82f,-117f,76f,-106f,
                66f,-96f,71f,-111f,57f,-113f)
            edge(color,1.15f,57f,-123f,84f,-129f,82f,-118f,75f,-107f,66f,-96f)
            drawCircle(Color(0xFFB88C97),4.8f,Offset(52f,-63f))
        }
    }
}

private fun DrawScope.titan(t: Float, rage: Float, color: Color, ko: Boolean) {
    // Volcanic juggernaut: grounded four-limbed silhouette and glowing fractures.
    val rock=Color(0xFF92636C)
    val black=Color(0xFF352642)
    val sun=Color(0xFFF4AE87)
    fun DrawScope.paw(x: Float, y: Float, turn: Float, dark: Boolean) {
        withTransform({ translate(x,y); rotate(turn,Offset.Zero) }) {
            metal(if (dark) rock else sun,black,-24f,23f,-22f,12f,-17f,-5f,-3f,-23f,17f,-15f,23f,0f,
                23f,23f,-28f,22f)
            facet(if (dark) black else rock,-21f,19f,-15f,9f,12f,5f,23f,0f,23f,23f,-28f,22f)
            edge(color.copy(alpha=.7f),1.4f,-6f,-16f,-8f,-4f,1f,-2f,-8f,13f)
            for (i in 0..2) facet(Color(0xFFE0AEA0),-23f+i*16f,16f,-22f+i*16f,23f,-12f+i*16f,23f,-13f+i*16f,17f)
        }
    }
    val wiggle = if (ko) 0f else sin(t*3f)*2f
    paw(-39f,-31f,4f,true)
    paw(52f,-33f,-9f,true)
    withTransform({ translate(-11f*rage,wiggle); rotate(-8f*rage,Offset(0f,-31f)) }) {
        glimmer(Offset(-15f,-73f),color,83f,.34f)
        metal(rock,black,-100f,-24f,-51f,-69f,-31f,-86f,-8f,-101f,31f,-94f,63f,-80f,73f,-54f,
            55f,-22f,11f,-19f,-34f,-25f,-50f,-39f)
        facet(sun,-28f,-81f,-7f,-103f,32f,-94f,48f,-83f,24f,-81f,-8f,-81f)
        facet(black,11f,-49f,38f,-62f,65f,-77f,73f,-57f,56f,-21f,13f,-20f)
        for (i in 0..3) {
            val x = -13f + i*19f
            val h= if (i%2==0) 126f else 117f
            metal(sun,rock,-h,-85f,x-14f,-87f,x+4f,-h,x+15f,-102f,x+12f,-89f)
            edge(color,.9f,x+4f,-h,x+8f,-107f,x+2f,-91f)
        }
        withTransform({ rotate(-13f*rage,Offset(-32f,-56f)) }) {
            metal(sun,black,-92f,-31f,-57f,-78f,-35f,-91f,-15f,-81f,-9f,-59f,-20f,-45f,-49f,-41f,
                -69f,-48f,-65f,-66f)
            facet(black,-64f,-52f,-48f,-54f,-32f,-59f,-19f,-48f,-35f,-39f,-58f,-41f)
            edge(sun,2f,-64f,-55f,-49f,-57f,-36f,-62f)
            edge(color,2.7f,-55f,-70f,-48f,-68f,-40f,-72f)
            facet(Color(0xFFF6DEB8),-61f,-50f,-64f,-37f,-54f,-46f)
            facet(Color(0xFFF6DEB8),-46f,-53f,-49f,-42f,-39f,-51f)
        }
        edge(color,1.9f,-1f,-85f,-9f,-64f,2f,-68f,-3f,-55f,8f,-53f,15f,-40f)
        edge(color.copy(alpha=.8f),1.3f,37f,-82f,27f,-68f,35f,-68f,30f,-57f)
    }
    paw(37f,-21f,5f,false)
    paw(-26f-16f*rage,-21f-11f*rage,-20f*rage,false)
}

private fun DrawScope.astral(t: Float, lift: Float, rage: Float, color: Color, ko: Boolean) {
    // An astronomical instrument slowly precessing around its black prism.
    val y=if (ko) -42f else -66f + lift
    withTransform({ translate(-14f*rage,y) }) {
        glimmer(Offset.Zero,color,83f,.32f)
        withTransform({ rotate(24f+sin(t)*19f-52f*rage,Offset.Zero) }) {
            drawOval(Color(0xFF674F60),Offset(-65f,-19f),Size(130f,38f),style=PathStroke(4f))
            drawOval(color,Offset(-65f,-19f),Size(130f,38f),style=PathStroke(1.3f))
            diamond(-64f,0f,8f,11f,color)
            diamond(64f,0f,8f,11f,color)
        }
        withTransform({ rotate(-38f+sin(t*2f)*13f,Offset.Zero) }) {
            drawOval(Color(0xFFB18A79),Offset(-48f,-28f),Size(96f,56f),style=PathStroke(1.7f))
            drawArc(color,119f,82f,false,Offset(-48f,-28f),Size(96f,56f),style=PathStroke(3f))
        }
        metal(Color(0xFFDAB582),Color(0xFF594369),-55f,48f,0f,-55f,26f,-34f,31f,-5f,0f,48f,-25f,13f,-34f,-19f)
        facet(Color(0xFF56475C),0f,-52f,15f,-27f,15f,10f,0f,44f,-14f,3f,-17f,-24f)
        facet(Color(0xFF22243A),0f,-50f,0f,44f,18f,6f,24f,-28f)
        edge(color,1.65f,-33f,-18f,-19f,-23f,0f,-54f,24f,-34f,30f,-6f,1f,46f)
        edge(color.copy(alpha=.83f),1.25f,0f,-53f,12f,-26f,17f,-3f,1f,46f)
        val core=Offset(-3f,-7f)
        glimmer(core,color,36f,.56f)
        diamond(core.x,core.y,13f+rage*6f,16f,color)
        diamond(core.x,core.y,7f,11f,abyss)
        diamond(core.x-2f,core.y-2f,3f+rage*3f,5f,color)
        if (!ko) {
            for (i in 0..3) {
                val angle=t+i*PI.toFloat()/2f
                val dx=cos(angle)*63f
                val dy=sin(angle)*45f
                diamond(dx,dy,2.6f,4.6f,color.copy(alpha=.85f))
            }
        }
    }
}

private fun DrawScope.archive(t: Float, lift: Float, rage: Float, color: Color, ko: Boolean) {
    // Separate slate folios orbit a mask of deep glass; in a counter they fan forwards.
    val y=if (ko) -37f else -56f+lift
    withTransform({ translate(-rage*17f,y) }) {
        glimmer(Offset.Zero,color,85f,.28f)
        for (side in listOf(-1f,1f)) {
            withTransform({ scale(side,1f,Offset.Zero) }) {
                for (i in 3 downTo 0) {
                    val wing = Offset(19f+i*11f,-15f-i*7f)
                    withTransform({ translate(wing.x,wing.y+sin(t*2f+i*.65f)*5f); rotate(i*10f-25f*rage,Offset.Zero) }) {
                        metal(Color(0xFFB9C9F0),Color(0xFF4F527A),-28f,29f,-9f,-29f,20f,-16f,18f,26f,-5f,34f,-12f,8f)
                        facet(Color(0xFF4B456A),-9f,-28f,-6f,9f,1f,28f,17f,25f,16f,-15f)
                        edge(color,.85f,-8f,-27f,19f,-16f,17f,25f,-4f,33f)
                        for (j in 0..2) edge(color.copy(alpha=.6f),.7f,-4f,-13f+j*7f,12f,-10f+j*7f)
                    }
                }
            }
        }
        metal(Color(0xFFCFD8ED),Color(0xFF494661),-77f,26f,1f,-77f,27f,-62f,30f,-24f,20f,10f,0f,29f,
            -20f,9f,-32f,-25f,-24f,-63f)
        facet(Color(0xFF151B3C),1f,-62f,20f,-53f,24f,-21f,13f,4f,0f,13f,-15f,3f,-24f,-24f,-18f,-53f)
        facet(Color(0xFF3B4269),-12f,-51f,5f,-62f,20f,-53f,6f,-50f,-13f,-25f,-20f,-29f)
        edge(color,1.4f,-26f,-30f,-22f,-59f,0f,-73f,25f,-60f,29f,-24f,17f,7f,0f,25f)
        glimmer(Offset(0f,-21f),color,26f,.58f)
        diamond(0f,-24f,10f,14f,color)
        diamond(0f,-24f,6f,9f,abyss)
        edge(color,1.2f,-7f,-7f,-4f,-12f,1f,-11f,6f,-15f)
        for (i in 0..2) {
            val yy=33f+i*10f
            diamond(sin(t*3f+i)*9f,yy,5f-i*1.1f,4f-i*.7f,color.copy(alpha=.95f-i*.22f))
        }
    }
}

private fun DrawScope.hitTrace(f: Float, ok: Boolean, heroX: Float, enemyX: Float) {
    val origin = Offset(if (ok) enemyX-36f else heroX+24f, if (ok) 95f else 104f)
    val c = if (ok) Color(0xFFD0FFF0) else crimson
    val p = 1f-f
    val alpha = f*f
    glimmer(origin,c,56f+22f*p,alpha*.67f)
    val sword = Path().apply {
        moveTo(origin.x-46f,origin.y+23f)
        quadraticTo(origin.x+7f,origin.y+2f,origin.x+52f,origin.y-39f)
        quadraticTo(origin.x+26f,origin.y+20f,origin.x-46f,origin.y+23f)
        close()
    }
    drawPath(sword,c.copy(alpha=alpha*.82f))
    drawArc(c.copy(alpha=alpha*.74f),-100f+p*55f,103f,false,
        origin-Offset(51f,46f),Size(102f,92f),style=PathStroke(1.3f+f*3f))
    for (i in 0..12) {
        val angle = (i*2.39f)
        val r = (20f + (i*17%44))*p + 13f
        val at = origin+Offset(cos(angle)*r,sin(angle)*r*.77f)
        diamond(at.x,at.y,(1.2f+i%3)*f,4f*f,c.copy(alpha=alpha*.88f))
    }
}
