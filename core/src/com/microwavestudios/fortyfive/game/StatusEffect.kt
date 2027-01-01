package com.microwavestudios.fortyfive.game

import com.badlogic.gdx.math.Vector2
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.game.card.Card
import com.microwavestudios.fortyfive.game.card.CardDamageModifier
import com.microwavestudios.fortyfive.game.card.CardModifierData
import com.microwavestudios.fortyfive.game.controller.GameController
import com.microwavestudios.fortyfive.game.controller.GameControllerImpl
import com.microwavestudios.fortyfive.game.controller.GameControllerImpl.Zone
import com.microwavestudios.fortyfive.game.controller.RevolverRotation
import com.microwavestudios.fortyfive.game.enemy.Enemy
import com.microwavestudios.fortyfive.game.widgets.StatusEffectBarCreator
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.utils.Promise
import com.microwavestudios.fortyfive.utils.Timeline
import com.microwavestudios.fortyfive.utils.Timeline.TimelineBuilderDSL
import com.microwavestudios.fortyfive.utils.Utils
import com.microwavestudios.fortyfive.utils.collectTimeline
import kotlin.math.floor
import kotlin.math.min

abstract class StatusEffect(
    val iconHandle: ResourceHandle,
) {

    abstract val name: String

    protected lateinit var controller: GameController

    open fun start(controller: GameController) {
        this.controller = controller
    }

    open fun modifyDamage(damage: Int): Int = damage

    open fun executeAfterRotation(rotation: RevolverRotation, target: StatusEffectTarget): Timeline? = null

    open fun executeOnEndTurn(target: StatusEffectTarget): Timeline? = null

    open fun executeOnTurnBegin(target: StatusEffectTarget): Timeline? = null

    open fun executeAfterDamage(damage: Int, target: StatusEffectTarget): Timeline? = null

    open fun executeAfterShot(): Timeline? = null

    open fun executeBeforeShot(
        target: StatusEffectTarget,
        card: Card,
        originalDamage: Int,
        damageChange: Promise<Int>
    ): Timeline? = null

    open fun executeAfterCardWasPlacedInRevolver(
        card: Card,
        controller: GameController
    ): Timeline? = null

    /**
     * @param dontApplyStatusEffect resolve to stop the status effect from being applied
     */
    open fun executeBeforeStatusEffectApplied(
        target: StatusEffectTarget,
        statusEffect: StatusEffect,
        dontApplyStatusEffect: Promise<Unit>
    ): Timeline? = null

    open fun allowCardForParrying(card: Card, controller: GameController): Boolean = true

    open fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = rotation

    open fun additionalEnemyDamage(damage: Int, target: StatusEffectTarget): Int = 0

    open fun disableEverlasting(): Boolean = false

    open fun onEnemyDeath(target: StatusEffectTarget): Timeline? = null

    open fun onEffectStart(target: StatusEffectTarget): Timeline? = null

    abstract fun canStackWith(other: StatusEffect): Boolean

    abstract fun stack(other: StatusEffect)

    abstract fun isStillValid(): Boolean

    abstract fun getDisplayText(): String

    abstract override fun equals(other: Any?): Boolean

    override fun hashCode(): Int {
        return this::class.qualifiedName?.hashCode() ?: 0
    }

    abstract fun increment(amount: Int)

    abstract fun parameterSum(): Int

    abstract fun toDisplayString(): String


    protected fun statusTemplate(name: String): String = $$"$status$$$name$status$"
}

abstract class PassiveEnemyAction(iconHandle: ResourceHandle) : StatusEffect(iconHandle) {

    private var valid: Boolean = true

    override fun isStillValid(): Boolean = valid

    override fun getDisplayText(): String = ""

    override fun increment(amount: Int) {
    }

    override fun parameterSum(): Int = 0

    override fun stack(other: StatusEffect) {
        throw RuntimeException("cant stack passive enemy actions")
    }

    override fun canStackWith(other: StatusEffect): Boolean = false
}

abstract class RotationBasedStatusEffect(
    iconHandle: ResourceHandle,
    duration: Int,
    private val skipFirstRotation: Boolean
) : StatusEffect(iconHandle) {

    var continueForever: Boolean = false
        private set

    private var hadFirstRotation = false

    var currentDuration: Int = duration
        private set

    override fun isStillValid(): Boolean =
        continueForever || currentDuration > 0

    override fun executeAfterRotation(
        rotation: RevolverRotation,
        target: StatusEffectTarget
    ): Timeline = Timeline.timeline {
        action {
            if (skipFirstRotation && !hadFirstRotation) {
                hadFirstRotation = true
                return@action
            }
            currentDuration -= rotation.amount
            currentDuration = currentDuration.coerceAtLeast(0)
        }
    }

    override fun getDisplayText(): String = if (!continueForever) {
        currentDuration.toString()
    } else {
        "inf"
    }

    protected fun extendDuration(extension: Int) {
        currentDuration += extension
    }

    protected fun continueForever() {
        continueForever = true
    }

    protected fun stackRotationEffect(other: RotationBasedStatusEffect) {
        currentDuration += other.currentDuration
        if (other.continueForever) continueForever = true
    }

    override fun increment(amount: Int) {
        extendDuration(amount)
    }

    override fun parameterSum(): Int = if (!continueForever) {
        currentDuration
    } else {
        0
    }
}

abstract class TurnBasedStatusEffect(
    iconHandle: ResourceHandle,
    duration: Int
) : StatusEffect(iconHandle) {

    protected var currentDuration: Int = duration
        private set

    var continueForever: Boolean = false
        private set

    override fun isStillValid(): Boolean =
        continueForever || currentDuration > 0

    override fun executeOnEndTurn(target: StatusEffectTarget): Timeline? = Timeline.timeline {
        action {
            currentDuration = (currentDuration - 1).coerceAtLeast(0)
        }
    }

    override fun getDisplayText(): String = if (!continueForever) {
        currentDuration.toString()
    } else {
        "inf"
    }

    protected fun extendDuration(extension: Int) {
        currentDuration += extension
    }

    protected fun reduceDuration(extension: Int) {
        currentDuration -= extension
    }

    protected fun continueForever() {
        continueForever = true
    }

    protected fun stackTurnEffect(other: TurnBasedStatusEffect) {
        currentDuration += other.currentDuration
        if (other.continueForever) continueForever = true
    }

    override fun increment(amount: Int) {
        extendDuration(amount)
    }

    override fun parameterSum(): Int = if (!continueForever) {
        currentDuration
    } else {
        0
    }
}

class Burning(
    rotations: Int,
    val percent: Float,
    continueForever: Boolean,
    val skipFirstRotation: Boolean,
) : RotationBasedStatusEffect(
    "burning_icon",
    rotations,
    skipFirstRotation,
) {

    init {
        if (continueForever) continueForever()
    }

    override val name: String = "burning"

    override fun executeAfterDamage(damage: Int, target: StatusEffectTarget): Timeline = Timeline.timeline {
        if (target is StatusEffectTarget.PlayerTarget) {
            FortyFive.logger.warn("BurningStatus", "Burning should only be used on the enemy, consider using BurningPlayer instead")
        }
        val additionalDamage = floor(damage * percent).toInt()
        include(target.damage(additionalDamage, controller))
    }

    override fun canStackWith(other: StatusEffect): Boolean = other is Burning && other.percent == percent

    override fun stack(other: StatusEffect) {
        other as Burning
        stackRotationEffect(other)
    }

    override fun toDisplayString(): String = "${statusTemplate("BURNING")} (${getDisplayText()})"

    override fun equals(other: Any?): Boolean = other is Burning
}

class BurningPlayer(
    rotations: Int,
    private val percent: Float,
    continueForever: Boolean,
    skipFirstRotation: Boolean,
) : RotationBasedStatusEffect(
    "burning_icon",
    rotations,
    skipFirstRotation,
) {

    init {
        if (continueForever) continueForever()
    }

    override val name: String = "burning"

    override fun canStackWith(other: StatusEffect): Boolean = other is BurningPlayer && other.percent == percent

    override fun additionalEnemyDamage(damage: Int, target: StatusEffectTarget): Int = floor(damage * percent).toInt()

    override fun stack(other: StatusEffect) {
        other as BurningPlayer
        stackRotationEffect(other)
    }

    override fun toDisplayString(): String = "${statusTemplate("BURNING")} (${getDisplayText()})"

    override fun equals(other: Any?): Boolean = other is BurningPlayer
}

class Poison(damage: Int) : StatusEffect("poison_icon") {

    override val name: String = "poison"

    var damage: Int = damage
        private set

    override fun executeOnEndTurn(target: StatusEffectTarget): Timeline = Timeline.timeline {
        parallelActions(
            Timeline.later {
                delay(300)
                include(target.damage(damage, controller))
                action { damage /= 2 }
            }.asAction(),
            target.animateStatusEffect(controller, this@Poison).asAction()
        )
    }

    fun discharge(turns: Int, target: StatusEffectTarget, controller: GameController): Timeline = Timeline.timeline {
        later {
            var damageAcc = 0
            var damage = damage
            repeat(turns) {
                damageAcc += damage
                damage /= 2
            }
            this@Poison.damage = damage
            include(target.damage(damageAcc, controller))
        }
    }

    fun removeValue(amount: Int): Timeline = Timeline.timeline {
        action { damage = (damage - amount).coerceAtLeast(0) }
    }

    override fun canStackWith(other: StatusEffect): Boolean = other is Poison

    override fun stack(other: StatusEffect) {
        other as Poison
        damage += other.damage
    }

    override fun increment(amount: Int) {
        damage += amount
    }

    override fun parameterSum(): Int = damage

    override fun isStillValid(): Boolean = damage > 0

    override fun getDisplayText(): String = damage.toString()

    override fun toDisplayString(): String = "${statusTemplate("POISON")} (${getDisplayText()})"

    override fun equals(other: Any?): Boolean = other is Poison
}

class Bewitched(
    private val turns: Int,
    private val rotations: Int,
    private val skipFirstRotation: Boolean,
) : StatusEffect("bewitched_icon") {

    override val name: String = "bewitched"

    private var turnOnEffectStart: Int = -1
    private var rotationOnEffectStart: Int = -1

    private var turnsDuration: Int = turns
    private var rotationDuration: Int = rotations

    override fun start(controller: GameController) {
        super.start(controller)
        turnOnEffectStart = controller.turnCounter
        rotationOnEffectStart = controller.revolverRotationCounter
        if (skipFirstRotation) rotationOnEffectStart++
    }

    override fun canStackWith(other: StatusEffect): Boolean = other is Bewitched

    override fun stack(other: StatusEffect) {
        other as Bewitched
        turnsDuration += other.turns
        rotationDuration += other.rotations
    }

    override fun isStillValid(): Boolean =
        controller.turnCounter < turnOnEffectStart + turnsDuration &&
        controller.revolverRotationCounter < rotationOnEffectStart + rotationDuration

    override fun getDisplayText(): String {
        val rotations = min(
            rotationOnEffectStart + rotationDuration - controller.revolverRotationCounter,
            rotationDuration
        )
        val turns = turnOnEffectStart + turnsDuration - controller.turnCounter
        return "$turns, $rotations"
    }

    override fun toDisplayString(): String = "${statusTemplate("BEWITCHED")} (${getDisplayText()})"

    override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = when (rotation) {
        is RevolverRotation.Right -> RevolverRotation.Left(rotation.amount)
        is RevolverRotation.Left -> RevolverRotation.Left(rotation.amount)
        else -> rotation
    }

    override fun increment(amount: Int) {
        turnsDuration += amount
        rotationDuration += amount
    }

    override fun parameterSum(): Int {
        val rotations = min(
            rotationOnEffectStart + rotationDuration - controller.revolverRotationCounter,
            rotationDuration
        )
        val turns = turnOnEffectStart + turnsDuration - controller.turnCounter
        return rotations + turns
    }

    override fun equals(other: Any?): Boolean = other is Bewitched

}

class Shield(private var shield: Int) : StatusEffect("shield_icon") {

    override val name: String = "shield"

    override fun canStackWith(other: StatusEffect): Boolean = other is Shield

    override fun stack(other: StatusEffect) {
        other as Shield
        shield += other.shield
    }

    override fun modifyDamage(damage: Int): Int {
        val shield = shield - damage
        this.shield = shield.coerceAtLeast(0)
        if (shield < 0) return -shield
        return 0
    }

    override fun executeOnTurnBegin(target: StatusEffectTarget): Timeline = Timeline.timeline {
        action { shield /= 2 }
    }

    override fun isStillValid(): Boolean = shield > 0

    override fun getDisplayText(): String = shield.toString()

    override fun toDisplayString(): String = "${statusTemplate("SHIELD")} (${getDisplayText()})"

    override fun increment(amount: Int) {
        shield += amount
    }

    override fun parameterSum(): Int = shield

    override fun equals(other: Any?): Boolean = other is Shield

}

class Frozen(shots: Int, private val skipFirstRotation: Boolean) : StatusEffect("frozen_icon") {

    var shots: Int = shots
        private set

    private var skipped: Boolean = false

    private val active: Boolean
        get() = !skipFirstRotation || skipped

    override val name: String = "frozen"

    override fun canStackWith(other: StatusEffect): Boolean = other is Frozen

    override fun stack(other: StatusEffect) {
        shots += (other as Frozen).shots
    }

    override fun executeAfterShot(): Timeline = Timeline.timeline {
        action {
            if (skipFirstRotation && !skipped) {
                skipped = true
                return@action
            }
            shots--
        }
    }

    override fun disableEverlasting(): Boolean = active

    override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation =
        if (active) RevolverRotation.None else rotation

    override fun isStillValid(): Boolean = shots > 0

    override fun getDisplayText(): String = shots.toString()

    override fun toDisplayString(): String = "${statusTemplate("FROZEN")} (${getDisplayText()})"

    override fun increment(amount: Int) {
        shots += amount
    }

    override fun parameterSum(): Int = shots

    override fun equals(other: Any?): Boolean = other is Frozen

}

class PoisonImmunity : PassiveEnemyAction("poison_immunity_icon") {

    override val name: String = "poison immunity"

    override fun executeBeforeStatusEffectApplied(
        target: StatusEffectTarget,
        statusEffect: StatusEffect,
        dontApplyStatusEffect: Promise<Unit>
    ): Timeline = Timeline.later {
        if (!shouldBeBlocked(statusEffect)) return@later
        if (dontApplyStatusEffect.isNotResolved) dontApplyStatusEffect.resolve(Unit)
        include(target.animateStatusEffect(controller, this@PoisonImmunity))
    }

    override fun onEffectStart(target: StatusEffectTarget): Timeline = Timeline.timeline {
        include(target.filterStatusEffectsTimeline(this@PoisonImmunity, controller, ::shouldBeBlocked))
    }

    private fun shouldBeBlocked(effect: StatusEffect): Boolean = effect is Poison

    override fun equals(other: Any?): Boolean = other is PoisonImmunity

    override fun toDisplayString(): String = statusTemplate("POISON IMMUNITY")
}

class Defiant(initialTimes: Int) : StatusEffect("defiant_icon") {

    override val name: String = "defiant"

    private var times = initialTimes

    override fun canStackWith(other: StatusEffect): Boolean = other is Defiant

    override fun stack(other: StatusEffect) {
        other as Defiant
        times += other.times
    }

    override fun executeBeforeStatusEffectApplied(
        target: StatusEffectTarget,
        statusEffect: StatusEffect,
        dontApplyStatusEffect: Promise<Unit>
    ): Timeline = Timeline.later {
        if (times < 1) return@later
        times--
        if (dontApplyStatusEffect.isNotResolved) dontApplyStatusEffect.resolve(Unit)
        include(target.animateStatusEffect(controller, this@Defiant))
    }

    override fun isStillValid(): Boolean = times > 0

    override fun getDisplayText(): String = times.toString()

    override fun equals(other: Any?): Boolean = other is Defiant

    override fun increment(amount: Int) {
        times += amount
    }

    override fun parameterSum(): Int = times

    override fun toDisplayString(): String = "${statusTemplate("DEFIANT")} (${getDisplayText()})"

}

class Weak(turns: Int) : TurnBasedStatusEffect("weak_icon", turns) {

    override val name: String = "weak"

    override fun canStackWith(other: StatusEffect): Boolean = other is Weak

    override fun stack(other: StatusEffect) {
        other as Weak
        stackTurnEffect(other)
    }

    override fun additionalEnemyDamage(
        damage: Int,
        target: StatusEffectTarget
    ): Int = -((damage.toDouble() / 2) + 0.5).toInt()

    override fun toDisplayString(): String = "${statusTemplate("WEAK")} (${getDisplayText()})"

    override fun equals(other: Any?): Boolean = other is Weak

}

class Fatigue(initialDamage: Int, initialTurns: Int) : StatusEffect("fatigue_icon") {

    private var damage = initialDamage
    private var turns = initialTurns

    override val name: String = "fatigue"

    private var changeCounter = 0

    override fun canStackWith(other: StatusEffect): Boolean = other is Fatigue

    private fun updateDamage(newDamage: Int) {
        damage = newDamage
        changeCounter++
        val counter = changeCounter
        controller.allCards.forEach { card ->
            val data = CardModifierData(
                "Fatigue Effect",
                keepActive = true,
                validityChecker = { _, _, _ -> isStillValid() && counter == changeCounter }
            )
            val modifier = CardDamageModifier(
                damage = -damage,
                data = data
            )
            card.addDamageModifier(modifier, controller)
        }
    }

    override fun onEffectStart(target: StatusEffectTarget): Timeline = Timeline.later {
        updateDamage(damage)
    }

    override fun executeOnEndTurn(target: StatusEffectTarget): Timeline = Timeline.later {
        turns = (turns - 1).coerceAtLeast(0)
    }

    override fun stack(other: StatusEffect) {
        other as Fatigue
        turns += other.turns
        updateDamage(damage + other.damage)
    }

    override fun isStillValid(): Boolean = turns > 0

    override fun getDisplayText(): String = "$damage, $turns"

    override fun equals(other: Any?): Boolean = other is Fatigue

    override fun increment(amount: Int) {
        turns += amount
        updateDamage(damage + amount)
    }

    override fun parameterSum(): Int = turns + damage

    override fun toDisplayString(): String = "${statusTemplate("FATIGUE")} (${getDisplayText()})"

}

class Bounty(turns: Int, reserves: Int) : StatusEffect("bounty_icon") {

    var turns: Int = turns
        private set

    var reserves: Int = reserves
        private set

    private var enemyDied: Boolean = false

    override val name: String = "bounty"

    override fun canStackWith(other: StatusEffect): Boolean = other is Bounty

    override fun stack(other: StatusEffect) {
        other as Bounty
        turns = other.turns
        reserves = other.reserves
    }

    override fun executeOnEndTurn(target: StatusEffectTarget): Timeline = Timeline.timeline {
        action { turns-- }
    }

    override fun onEnemyDeath(target: StatusEffectTarget): Timeline = Timeline.timeline {
        require(target is StatusEffectTarget.EnemyTarget) { "Bounty can only be used on enemy" }
        include(target.animateStatusEffect(controller, this@Bounty))
        action {
            enemyDied = true
            controller.gainReserves(reserves, target.enemy.actor?.let { { it } })
        }
    }

    override fun isStillValid(): Boolean = turns > 0 && !enemyDied

    override fun getDisplayText(): String = "$turns, $reserves"

    override fun toDisplayString(): String = "${statusTemplate("BOUNTY")} (${getDisplayText()})"

    override fun equals(other: Any?): Boolean = other is Bounty

    override fun increment(amount: Int) {
        turns += amount
        reserves += amount
    }

    override fun parameterSum(): Int = turns + reserves
}

class HeatRepellent : PassiveEnemyAction("heat_repellent_icon") {

    override val name: String = "heat repellent"

    override fun executeBeforeStatusEffectApplied(
        target: StatusEffectTarget,
        statusEffect: StatusEffect,
        dontApplyStatusEffect: Promise<Unit>
    ): Timeline = Timeline.timeline {
        if (statusEffect !is Burning) return@timeline
        val newEffect = BurningPlayer(
            statusEffect.currentDuration,
            statusEffect.percent,
            statusEffect.continueForever,
            statusEffect.skipFirstRotation
        )
        include(controller.tryApplyStatusEffectToPlayerTimeline(newEffect, null))
        include(target.animateStatusEffect(controller, this@HeatRepellent))
    }

    override fun toDisplayString(): String = statusTemplate("HEAT REPELLENT")

    override fun isStillValid(): Boolean = true

    override fun equals(other: Any?): Boolean = other is HeatRepellent
}

class WardOfTheWitch : PassiveEnemyAction("ward_of_the_witch_icon") {

    override val name: String = "ward of the witch"

    override fun executeAfterRotation(
        rotation: RevolverRotation,
        target: StatusEffectTarget
    ): Timeline = Timeline.later {
        require(target is StatusEffectTarget.EnemyTarget)
        if (rotation.amount == 0) return@later
        include(target.animateStatusEffect(controller, this@WardOfTheWitch))
        include(target.enemy.addCoverTimeline(rotation.amount))
    }

    override fun toDisplayString(): String = statusTemplate("WARD OF THE WITCH")

    override fun equals(other: Any?): Boolean = other is WardOfTheWitch
}

class Hawkeye : PassiveEnemyAction("hawkeye_icon") {

    override val name: String = "hawkeye"

    override fun onEffectStart(target: StatusEffectTarget): Timeline = Timeline.later {
        controller.gameEvents.watchFor<GameControllerImpl.Events.CardsDrawnEvent> { event ->
            if (event.isSpecial) event.append { markCards(event.amount, target) }
        }
    }

    private fun TimelineBuilderDSL.markCards(amount: Int, target: StatusEffectTarget) {
        include(target.animateStatusEffect(controller, this@Hawkeye))
        repeat(amount) { later {
            val notMarked = controller
                .allCards
                .filter { it.zone == Zone.REVOLVER || it.zone == Zone.HAND }
                .filter { !it.isMarked }
            if (notMarked.isEmpty()) return@later
            include(notMarked.random(controller.random).mark(controller))
        } }
    }

    override fun equals(other: Any?): Boolean = other is Hawkeye

    override fun toDisplayString(): String = statusTemplate("HAWKEYE")

}

class Ethereal : PassiveEnemyAction("ethereal_icon") {

    override val name: String = "ethereal"

    private var ignoreDamage = true

    override fun executeBeforeShot(
        target: StatusEffectTarget,
        card: Card,
        originalDamage: Int,
        damageChange: Promise<Int>
    ): Timeline = Timeline.later {
        if (!ignoreDamage) return@later
        ignoreDamage = false
        damageChange.resolve(0)
        include(target.animateStatusEffect(controller, this@Ethereal))
    }

    override fun executeOnTurnBegin(target: StatusEffectTarget): Timeline = Timeline.timeline {
        action { ignoreDamage = true }
    }

    override fun getDisplayText(): String = if (ignoreDamage) "1" else "0"

    override fun equals(other: Any?): Boolean = other is Ethereal

    override fun toDisplayString(): String = statusTemplate("ETHEREAL")

}

class Ominous(
    damage: Int,
    turns: Int,
    continueForever: Boolean
) : TurnBasedStatusEffect("ominous_icon", turns) {

    override val name: String = "ominous"

    private var damage: Int = damage

    init {
        if (continueForever) continueForever()
    }

    override fun executeAfterCardWasPlacedInRevolver(
        card: Card,
        controller: GameController
    ): Timeline = Timeline.timeline { later {
        var slot = controller.slotOfCard(card) ?: return@later
        slot = Utils.convertSlotRepresentation(slot)
        if (slot % 2 == 0) return@later
        val selector = SelectorFactory.getCardInRevolverSelector(controller, "Select bullet that gets -$damage dmg")
        val promise = selector.startSelect()
        waitForPromise(promise)
        later {
            val result = promise.getOrNull() ?: return@later
            val modifier = CardDamageModifier(
                damage = -damage,
                data = CardModifierData("Ominous Statuseffect")
            )
            result.addDamageModifier(modifier, controller)
        }
    } }

    override fun canStackWith(other: StatusEffect): Boolean = other is Ominous && other.damage == damage

    override fun stack(other: StatusEffect) {
        require(other is Ominous)
        require(other.damage == damage) { "Can't stack Ominous effects with different damage values" }
        stackTurnEffect(other)
    }

    override fun getDisplayText(): String = if (continueForever) {
        "($damage, inf)"
    } else {
        "($damage, $currentDuration)"
    }

    override fun equals(other: Any?): Boolean = other is Ominous

    override fun increment(amount: Int) {
        super.increment(amount)
        damage += amount
    }

    override fun parameterSum(): Int = if (continueForever) {
        damage
    } else {
        currentDuration + damage
    }

    override fun toDisplayString(): String = "${statusTemplate("OMINOUS")} (${getDisplayText()})"

}

class DeterringAura : PassiveEnemyAction("deterring_aura_icon") {

    override val name: String = "deterring aura"

    override fun allowCardForParrying(
        card: Card,
        controller: GameController
    ): Boolean = card.curDamage(controller) >= card.baseDamage

    override fun equals(other: Any?): Boolean = other is DeterringAura

    override fun toDisplayString(): String = statusTemplate("DETERRING AURA")

}

typealias StatusEffectCreator = (GameController?, Card?, skipFirstRotation: Boolean) -> StatusEffect


sealed class StatusEffectTarget {

    class EnemyTarget(val enemy: Enemy) : StatusEffectTarget() {

        override fun damage(damage: Int, controller: GameController) =
            enemy.damage(damage, triggeredByStatusEffect = true)

        override fun getAllStatusEffects(controller: GameController): List<StatusEffect> = enemy.statusEffects

        override fun removeStatusEffectTimeline(
            effect: StatusEffect,
            controller: GameController
        ): Timeline = controller.removeEnemyStatusEffect(enemy, effect)

        override fun animateStatusEffect(
            controller: GameController,
            effect: StatusEffect,
            moveBy: Vector2?,
            scale: Float,
            time: Int
        ): Timeline {
            val moveBy = moveBy ?: Vector2(0f, 100f)
            val event = StatusEffectBarCreator.AnimateStatusEffectEvent(
                effect, moveBy, scale, time
            )
            enemy.enemyEvents.fire(event)
            return event.timeline.getOr(Timeline.emptyTimeline)
        }
    }

    object PlayerTarget : StatusEffectTarget() {

        override fun damage(damage: Int, controller: GameController): Timeline =
            controller.damagePlayerTimeline(damage, triggeredByStatusEffect = true)

        override fun getAllStatusEffects(
            controller: GameController
        ): List<StatusEffect> = controller.playerStatusEffects

        override fun removeStatusEffectTimeline(
            effect: StatusEffect,
            controller: GameController
        ): Timeline = controller.removePlayerStatusEffect(effect)

        override fun animateStatusEffect(
            controller: GameController,
            effect: StatusEffect,
            moveBy: Vector2?,
            scale: Float,
            time: Int
        ): Timeline {
            val moveBy = moveBy ?: Vector2(80f, 200f)
            val event = StatusEffectBarCreator.AnimateStatusEffectEvent(
                effect, moveBy, scale, time
            )
            controller.gameEvents.fire(event)
            return event.timeline.getOr(Timeline.emptyTimeline)
        }
    }

    abstract fun damage(damage: Int, controller: GameController): Timeline

    abstract fun getAllStatusEffects(controller: GameController): List<StatusEffect>

    abstract fun removeStatusEffectTimeline(effect: StatusEffect, controller: GameController): Timeline

    abstract fun animateStatusEffect(
        controller: GameController,
        effect: StatusEffect,
        moveBy: Vector2? = null,
        scale: Float = 4f,
        time: Int = 300
    ): Timeline

    fun filterStatusEffectsTimeline(
        thisEffect: StatusEffect,
        controller: GameController,
        remove: (StatusEffect) -> Boolean
    ): Timeline = Timeline.timeline { later {
        val statusEffects = getAllStatusEffects(controller)
        val toRemove = statusEffects.filter { it != thisEffect && remove(it) }
        toRemove
            .map { removeStatusEffectTimeline(it, controller) }
            .collectTimeline()
            .let { include(it) }
    } }
}
