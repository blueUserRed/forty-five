package com.microwavestudios.fortyfive.game.enemy

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.Batch
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.rendering.BetterShader
import com.microwavestudios.fortyfive.resources.ResourceBorrower
import com.microwavestudios.fortyfive.screen.RenderableScreen
import com.microwavestudios.fortyfive.screen.actors.CustomGroup
import com.microwavestudios.fortyfive.utils.Promise
import com.microwavestudios.fortyfive.utils.Timeline

interface EnemyOverlay {

    fun healAnimationTimeline(): Timeline
}

class EnemyOverlayActor(screen: RenderableScreen) : CustomGroup(screen), EnemyOverlay, ResourceBorrower {

    private val transparent: Promise<Texture> =
        FortyFive.resourceManager.request(this, screen.lifetime, "transparent_texture")

    private val shader: Promise<BetterShader> =
        FortyFive.resourceManager.request(this, screen.lifetime, "enemy_heal_shader")

    private var inHealAnim: Boolean = false

    override fun draw(batch: Batch?, parentAlpha: Float) {
        if (!inHealAnim) return
        batch ?: return
        val transparent = transparent.getOrNull() ?: return
        val shader = shader.getOrNull() ?: return

        batch.flush()
        shader.shader.bind()
        shader.prepare(screen)
        batch.shader = shader.shader
        batch.draw(transparent, x, y, width, height)
        batch.flush()
        batch.shader = null
    }

    override fun healAnimationTimeline(): Timeline = Timeline.later {
        if (FortyFive.globalSave.reduceEffects) return@later
        action {
            inHealAnim = true
            shader.then { it.resetReferenceTime() }
        }
        delay(1000)
        action { inHealAnim = false }
    }
}
