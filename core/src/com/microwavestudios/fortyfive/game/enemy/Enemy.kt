package com.microwavestudios.fortyfive.game.enemy

import com.badlogic.gdx.scenes.scene2d.Actor
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.game.*
import com.microwavestudios.fortyfive.game.controller.GameController
import com.microwavestudios.fortyfive.game.controller.RevolverRotation
import com.microwavestudios.fortyfive.onjNamespaces.OnjStatusEffect
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.utils.*
import onj.value.OnjArray
import onj.value.OnjObject
import java.lang.Integer.max

data class EnemyPrototype(
    val name: String,
    val baseHealth: Int,
    private val creator: (health: Int) -> Enemy
) {
    fun create(health: Int): Enemy = creator(health)
}

class Enemy(
    val name: String,
    val inherentScale: Float,
    val shadowScale: Float,
    val drawableHandle: ResourceHandle,
    val health: Int,
    val passives: List<StatusEffectCreator>,
    private val brain: EnemyBrain
) {

    val logTag = "$name-${++instanceCounter}"

    val enemyEvents: EventPipeline = EventPipeline()

    var actor: Actor? = null

    private lateinit var overlay: EnemyOverlay

    /**
     * the current lives of this enemy
     */
    var currentHealth: Int = health
        private set(value) {
            FortyFive.logger.debug(logTag, "enemy health updated: new health = $field ")
            val defeated = field > 0 && value <= 0
            field = max(value, -300)
            enemyEvents.fire(HealthChangedEvent)
            if (defeated) {
                enemyEvents.fire(EnemyDefeated)
                nextEnemyAction = NextEnemyAction.None
                enemyEvents.fire(EnemyActionChangedEvent(nextEnemyAction))
            }
        }

    val isDefeated: Boolean
        get() = currentHealth <= 0

    var currentCover: Int = 0
        private set(value) {
            field = value
            FortyFive.logger.debug(logTag, "enemy cover updated: new cover = $field")
        }

    val statusEffects: List<StatusEffect>
        field: MutableList<StatusEffect> = mutableListOf()

    private var nextEnemyAction: NextEnemyAction = NextEnemyAction.None

    fun setup(controller: GameController): Timeline = Timeline.timeline {
        passives.forEach {
            val effect = it(controller, null, false)
            include(controller.tryApplyStatusEffectToEnemyTimeline(effect, this@Enemy))
        }
    }

    fun setOverlay(overlay: EnemyOverlay) {
        this.overlay = overlay
    }

    fun chooseNewAction(
        controller: GameController,
        difficulty: Double,
    ) {
        val selectedAction = brain.selectAction(this, controller, difficulty)
        val action = controller
            .encounterBehaviours
            .fold(selectedAction) { acc, cur -> cur.modifyChosenEnemyAction(acc) }
        nextEnemyAction = action
        when (action) {
            is NextEnemyAction.ShownEnemyAction -> {
                action.action.onSelected(this, controller)
                action.action.onShow(this, controller)
            }
            is NextEnemyAction.HiddenEnemyAction -> action.action.onSelected(this, controller)
            else -> {}
        }
        enemyEvents.fire(EnemyActionChangedEvent(nextEnemyAction))
    }

    fun resolveAction(controller: GameController, difficulty: Double) {
        val nextEnemyAction = nextEnemyAction
        if (nextEnemyAction !is NextEnemyAction.HiddenEnemyAction) return
        val shownAction = NextEnemyAction.ShownEnemyAction(nextEnemyAction.action)
        nextEnemyAction.action.onShow(this, controller)
        this.nextEnemyAction = shownAction
        enemyEvents.fire(EnemyActionChangedEvent(shownAction))
    }

    fun executeAction(controller: GameController): Timeline? = when (val action = nextEnemyAction) {
        is NextEnemyAction.HiddenEnemyAction -> action.action.getTimeline(this, controller)
        is NextEnemyAction.ShownEnemyAction -> action.action.getTimeline(this, controller)
        is NextEnemyAction.None -> null
    }

    /**
     * don't use directly; use [GameController.tryApplyStatusEffectToEnemyTimeline]
     * @return true if the effect was stacked
     */
    fun applyEffect(effect: StatusEffect, controller: GameController): Boolean {
        if (isDefeated) return false
        FortyFive.logger.debug(logTag, "status effect $effect applied to enemy")
        val effectToStack = statusEffects.find { it.canStackWith(effect) }
        if (effectToStack != null) {
            FortyFive.logger.debug(logTag, "stacked with $effectToStack")
            effectToStack.stack(effect)
            return true
        }
        effect.start(controller)
        statusEffects.add(effect)
        enemyEvents.fire(StatusEffectAdded(effect))
        return false
    }

    fun executeStatusEffectsOnTurnBegin(): Timeline = statusEffects
        .mapNotNull { it.executeOnTurnBegin(StatusEffectTarget.EnemyTarget(this)) }
        .collectTimeline()

    fun executeStatusEffectsAfterTurn(): Timeline = statusEffects
        .mapNotNull { it.executeOnEndTurn(StatusEffectTarget.EnemyTarget(this)) }
        .collectTimeline()

    fun executeStatusEffectsAfterDamage(damage: Int): Timeline = statusEffects
        .mapNotNull { it.executeAfterDamage(damage, StatusEffectTarget.EnemyTarget(this)) }
        .collectTimeline()

    fun executeStatusEffectsAfterRevolverRotation(rotation: RevolverRotation): Timeline = statusEffects
        .mapNotNull { it.executeAfterRotation(rotation, StatusEffectTarget.EnemyTarget(this)) }
        .collectTimeline()

    fun executeStatusEffectsAfterShot(): Timeline = statusEffects
        .mapNotNull { it.executeAfterShot() }
        .collectTimeline()

    fun checkStatusEffectValidity(): List<StatusEffect> {
        val toRemove = statusEffects.filter { !it.isStillValid() }
        statusEffects.removeAll(toRemove)
        toRemove.forEach { enemyEvents.fire(StatusEffectRemoved(it)) }
        return toRemove
    }

    /**
     * dont use directly; use [GameController.removeEnemyStatusEffect]
     */
    fun removeStatusEffect(effect: StatusEffect) {
        val removed = statusEffects.remove(effect)
        if (!removed) return
        enemyEvents.fire(StatusEffectRemoved(effect))
    }

    fun addCoverTimeline(amount: Int): Timeline = Timeline.timeline {
        action {
            currentCover += amount
        }
    }

    /**
     * use via [GameController.healEnemy]
     */
    fun heal(amount: Int): Timeline = Timeline.later {
        require(amount > 0) { "heal amount must be positive" }
        if (isDefeated) return@later
        currentHealth += amount
        include(overlay.healAnimationTimeline())
    }

    /**
     * reduces the enemies lives by [damage]
     */
    fun damage(damage: Int, triggeredByStatusEffect: Boolean = false, isPiercing: Boolean = false): Timeline = Timeline.timeline {
        var remaining = 0
        var healthBefore = 0
        action { healthBefore = currentHealth }

        if (!isPiercing) {
            later {
                remaining = max(damage - currentCover, 0)
                if (currentCover == 0) return@later
                currentCover -= damage
                if (currentCover < 0) currentCover = 0
            }
        } else {
            action {
                remaining = max(damage, 0)
            }
        }

        var wasDefeated = false

        later {
            if (remaining != 0) currentHealth -= remaining
            wasDefeated = healthBefore > 0 && currentHealth <= 0
        }

        includeLater(
            { executeStatusEffectsAfterDamage(damage) },
            { remaining != 0 && !triggeredByStatusEffect }
        )

        later {
            if (!wasDefeated) return@later
            statusEffects
                .mapNotNull { it.onEnemyDeath(StatusEffectTarget.EnemyTarget(this@Enemy)) }
                .collectTimeline()
                .let { include(it) }
            action {
                val statusEffects = statusEffects.toMutableList()
                statusEffects.forEach { removeStatusEffect(it) }
            }
        }
    }

    override fun toString(): String {
        return logTag
    }

    data object HealthChangedEvent
    data object EnemyDefeated
    data class StatusEffectAdded(val statusEffect: StatusEffect)
    data class StatusEffectRemoved(val statusEffect: StatusEffect)
    data class PlayChargeAnimationEvent(val timeline: Promise<Timeline> = Promise())
    data class EnemyActionChangedEvent(val nextAction: NextEnemyAction)

    companion object {

        private var instanceCounter = 0

        fun readEnemies(arr: OnjArray): List<EnemyPrototype> = arr
            .value
            .map { it as OnjObject }
            .map {
                EnemyPrototype(
                    it.get<String>("name"),
                    it.get<Long>("baseHealth").toInt(),
                ) { health -> readEnemy(it, health) }
            }
        
        fun readEnemy(onj: OnjObject, health: Int): Enemy {
            val drawableHandle = onj.get<String>("texture")
            val enemy = Enemy(
                onj.get<String>("name"),
                onj.get<Double>("inherentScale").toFloat(),
                onj.get<Double>("shadowScale").toFloat(),
                drawableHandle,
                health,
                onj.getOr<OnjArray?>("passives", null)?.value?.map { creator ->
                    creator as OnjStatusEffect
                    creator.value
                } ?: listOf(),
                EnemyBrain.fromOnj(onj)
            )
            return enemy
        }

    }

}
