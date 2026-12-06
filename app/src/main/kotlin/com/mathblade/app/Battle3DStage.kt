package com.mathblade.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mathblade.app.filament.FilamentEngine
import com.mathblade.app.filament.FilamentStage
import com.mathblade.app.filament.ProceduralScene
import com.mathblade.app.filament.SceneController
import com.mathblade.core.CombatAnimationState
import com.mathblade.core.Operation

/**
 * 3D battle stage backed by Filament. The 2D HUD and answer panel are drawn
 * on top by [BattleScreen]; this composable owns only the 3D world.
 */
@Composable
fun Battle3DStage(
    monsterId: String,
    operation: Operation,
    armorId: String,
    swordId: String,
    animation: CombatAnimationState,
    hurt: Boolean,
    phase: Int,
    modifier: Modifier = Modifier
) {
    // Mutable world state read by the render loop each frame. Writes here are
    // cheap and never recreate the GL engine.
    val world = remember {
        object {
            var scene: ProceduralScene? = null
            var engine: FilamentEngine? = null
            var currentMonster: String = ""
            var currentArmor: String = ""
            var currentSword: String = ""
            var lastAnimation: CombatAnimationState = CombatAnimationState.IDLE
            var attackTriggered = false
            var hurtTriggered = false
        }
    }

    world.currentMonster = monsterId
    world.currentArmor = armorId
    world.currentSword = swordId
    if (animation == CombatAnimationState.HERO_ATTACK && world.lastAnimation != CombatAnimationState.HERO_ATTACK) {
        world.attackTriggered = true
    }
    if (hurt && world.lastAnimation != CombatAnimationState.HERO_HURT) {
        world.hurtTriggered = true
    }
    world.lastAnimation = animation

    val controller = remember {
        object : SceneController {
            override fun update(dt: Float) {
            val scene = world.scene ?: return
            val engine = world.engine ?: return
            if (world.currentMonster.isNotEmpty() && scene.monster == null) {
                scene.setMonster(world.currentMonster)
                scene.monster?.let { engine.addEntity(it.entity) }
            }
            scene.hero.setArmor(world.currentArmor)
            scene.hero.setSword(world.currentSword)
            if (world.attackTriggered) {
                scene.attack()
                world.attackTriggered = false
            }
            if (world.hurtTriggered) {
                scene.heroHurt()
                world.hurtTriggered = false
            }
            scene.update(dt)
            }
        }
    }

    FilamentStage(
        modifier = modifier,
        controller = controller,
        onReady = { readyEngine ->
            world.engine = readyEngine
            val scene = ProceduralScene(readyEngine.engine())
            world.scene = scene
            readyEngine.addEntity(scene.hero.entity)
            readyEngine.addEntity(scene.arena.entity)
            scene.setMonster(monsterId)
            scene.monster?.let { readyEngine.addEntity(it.entity) }
            scene.hero.setArmor(armorId)
            scene.hero.setSword(swordId)
        }
    )
}
