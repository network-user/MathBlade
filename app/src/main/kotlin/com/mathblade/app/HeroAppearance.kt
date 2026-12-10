package com.mathblade.app

import androidx.compose.ui.graphics.Color
import com.mathblade.core.SaveData
import com.mathblade.core.Titles

/**
 * Внешность героя, вычисляемая из сохранения.
 *
 * Это единственное место, где решается, как выглядит персонаж: доспех
 * задаёт цвет и металлический отблеск, меч — цвет клинка и стихию удара,
 * амулет — ауру, титул — знак ранга, серия — силу свечения. Сцена боя и
 * лагерь только рисуют то, что здесь посчитано, поэтому вид не может
 * разойтись между экранами.
 *
 * Почему слои, а не отдельный арт: в проекте нет PNG надетой брони,
 * поэтому «надеть доспех» показывается тонированием силуэта и блеском,
 * а не сменой картинки. Как только появятся спрайты брони, меняется
 * только [HeroAppearance] — экраны и рендер останутся прежними.
 */
data class HeroAppearance(
    /** Основной цвет доспеха: им тонируется силуэт. */
    val armorTint: Color,
    /** Цвет металлического отблеска; для ткани почти прозрачный. */
    val armorSheen: Color,
    /** 0 — холст, 1 — кожа, 2 — кольчуга. Управляет силой блеска. */
    val plate: Int,
    /** Цвет клинка. */
    val bladeColor: Color,
    /** Стихия удара: цвет вспышки и частиц при попадании. */
    val element: BladeElement,
    /** Аура амулета под фигурой; null — амулета нет. */
    val amuletAura: Color?,
    /** Знак ранга над фигурой: мастер и архимаг. */
    val rankCrown: Boolean,
    /** Серия верных ответов 0..; влияет на яркость свечения. */
    val streakTier: Int
) {
    /** Насколько ярко светится фигура от серии: 0f — спокойно, 1f — максимум. */
    val streakGlow: Float get() = (streakTier.coerceIn(0, 5) / 5f)

    companion object {
        fun from(save: SaveData): HeroAppearance = build(
            armorId = save.armorId,
            swordId = save.equippedSword,
            amuletId = save.amuletId,
            totalDamage = save.totalDamage,
            streak = save.currentStreak
        )

        /** Облик только по доспеху и мечу: для сцены, где нет полного сейва. */
        fun weaponOnly(armorId: String, swordId: String): HeroAppearance = build(
            armorId = armorId,
            swordId = swordId,
            amuletId = null,
            totalDamage = 0L,
            streak = 0
        )

        private fun build(
            armorId: String,
            swordId: String,
            amuletId: String?,
            totalDamage: Long,
            streak: Int
        ): HeroAppearance {
            val armor = when (armorId) {
                "leather" -> Triple(Color(0xFFB87A42), Color(0xFF6A4426), 1)
                "chainmail" -> Triple(Color(0xFFAFC0D2), Color(0xFF7E93AB), 2)
                else -> Triple(Color(0xFF8E7358), Color(0xFF5C4A38), 0)
            }
            val blade = when (swordId) {
                "caravan" -> Color(0xFFF0C45A) to BladeElement.NONE
                "remainder" -> Color(0xFF8CE4DC) to BladeElement.ICE
                "archmage" -> Color(0xFFC9A6FF) to BladeElement.ARCANE
                "apprentice" -> Color(0xFFDDE8F2) to BladeElement.NONE
                else -> Color(0xFFC47750) to BladeElement.FIRE
            }
            val aura = when (amuletId) {
                "beads" -> Color(0xFF8FD18A)
                "hourglass" -> Color(0xFF6D9BD6)
                else -> null
            }
            val title = Titles.titleFor(totalDamage)
            return HeroAppearance(
                armorTint = armor.first,
                armorSheen = armor.second,
                plate = armor.third,
                bladeColor = blade.first,
                element = blade.second,
                amuletAura = aura,
                rankCrown = title == "title_master" || title == "title_archmage",
                streakTier = streak.coerceAtLeast(0)
            )
        }
    }
}

/** Стихия клинка: определяет цвет вспышки и частиц удара. */
enum class BladeElement(val glow: Color?, val spark: Color) {
    NONE(null, Color(0xFFFFE9B0)),
    FIRE(Color(0xFFFF6B2E), Color(0xFFFFA24C)),
    ICE(Color(0xFF6FD0F5), Color(0xFFBFEFFF)),
    ARCANE(Color(0xFFB07BFF), Color(0xFFE0C8FF))
}
