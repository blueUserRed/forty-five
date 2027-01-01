package com.microwavestudios.fortyfive.game.enemy

import com.badlogic.gdx.scenes.scene2d.Touchable
import com.microwavestudios.fortyfive.game.BurningPlayer
import com.microwavestudios.fortyfive.game.Poison
import com.microwavestudios.fortyfive.game.StatusEffect
import com.microwavestudios.fortyfive.game.controller.GameController
import com.microwavestudios.fortyfive.game.StatusEffectCreator
import com.microwavestudios.fortyfive.game.StatusEffectTarget
import com.microwavestudios.fortyfive.game.card.Card
import com.microwavestudios.fortyfive.game.card.CardDamageModifier
import com.microwavestudios.fortyfive.game.card.CardModifierData
import com.microwavestudios.fortyfive.game.card.CardType
import com.microwavestudios.fortyfive.game.card.DetailDescriptionHandler
import com.microwavestudios.fortyfive.game.controller.GameControllerImpl.Zone
import com.microwavestudios.fortyfive.game.controller.RevolverRotation
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.screen.actors.CustomAlign
import com.microwavestudios.fortyfive.screen.actors.CustomBox
import com.microwavestudios.fortyfive.screen.actors.FlexDirection
import com.microwavestudios.fortyfive.screen.screenBuilder.ScreenCreator
import com.microwavestudios.fortyfive.utils.*

abstract class EnemyAction(protected val data: EnemyActionData?) {

    abstract val defaultTitle: String
    abstract val defaultDescription: String
    abstract val defaultIcon: ResourceHandle
    open val defaultSecondaryIcon: ResourceHandle? = null

    open val hasIndicatorText: Boolean = true
    abstract val indicatorText: String

    open val isSpecial: Boolean = true

    val title: String
        get() = data?.overrideTitle ?: defaultTitle

    val description: String
        get() = data?.overrideDescription ?: defaultDescription

    val icon: ResourceHandle
        get() = data?.overrideIcon ?: defaultIcon

    val secondaryIcon: ResourceHandle?
        get() = data?.overrideSecondaryIcon ?: defaultSecondaryIcon

    open fun onSelected(
        enemy: Enemy,
        controller: GameController
    ) {}

    open fun onShow(
        enemy: Enemy,
        controller: GameController
    ) {}

    abstract fun getTimeline(
        enemy: Enemy,
        controller: GameController
    ): Timeline

    abstract fun copy(data: EnemyActionData?): EnemyAction

    protected fun getAdditionalDamage(
        originalDamage: Int,
        data: EnemyActionData
    ): List<Pair<String, Int>> {
        val controller = data.controller
        val enemy = data.enemy
        val playerModifiers = controller
            .playerStatusEffects
            .zip { it.additionalEnemyDamage(originalDamage, StatusEffectTarget.PlayerTarget) }
            .filter { it.second != 0 }
            .mapFirst { it.iconHandle }
        val enemyModifiers = enemy
            .statusEffects
            .zip { it.additionalEnemyDamage(originalDamage, StatusEffectTarget.EnemyTarget(enemy)) }
            .filter { it.second != 0 }
            .mapFirst { it.iconHandle }
        return playerModifiers + enemyModifiers
    }

    context(creator: ScreenCreator, parent: CustomBox)
    open fun buildHiddenActionIndicator() {
        buildDefaultActionIndicator({ "?" }, "unknown_icon", null)
    }

    context(creator: ScreenCreator, parent: CustomBox)
    open fun buildShownActionIndicator() {
        buildDefaultActionIndicator({ indicatorText }, icon, secondaryIcon)
    }

    context(creator: ScreenCreator, parent: CustomBox)
    protected fun buildDefaultActionIndicator(
        text: () -> String?,
        iconHandle: String,
        secondaryIconHandle: String?
    ): Unit = with(creator) { with(parent) {
        image {
            backgroundHandle = iconHandle
            width = 45f
            height = 45f
        }

        if (secondaryIconHandle != null) image {
            backgroundHandle = secondaryIconHandle
            width = 30f
            height = 30f
        }

        if (hasIndicatorText) horizontalSpacer(2f)
        if (hasIndicatorText) group {
            height = 40f
            backgroundHandle = "wood_box"
            touchable = Touchable.disabled
            var curText: String? = text()
            val label = advancedText("roadgeek", Colors.FortyWhite, 23) {
                relativeHeight(58f)
                setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
                centerX()
                centerY()
                wrap = false
                touchable = Touchable.disabled
                syncWidth()
            }
            isVisible = curText != null && curText != ""
            onLayoutAndNow { width = (label.width + 25).coerceAtLeast(40f) }
            onUpdate {
                val newText = text()
                if (newText == curText) return@onUpdate
                isVisible = curText != null && curText != ""
                curText = newText
                label.setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
            }
        }
    } }

    private interface DamageAction {

        fun buildDefaultDescription(
            damage: Int?,
            data: EnemyActionData?,
            isPiercing: Boolean,
            additionalExplanation: String?,
            additionalFn: (Int, EnemyActionData) -> List<Pair<String, Int>>
        ): String {
            data ?: return ""
            val baseDmg = damage ?: return ""
            val additional = additionalFn(baseDmg, data)
            val damage = baseDmg + additional.sumOf { it.second }
            val builder = StringBuilder("The enemy deals $damage damage\n\n")
            if (isPiercing) {
                builder.append("Piercing: Shield will have no effect, but the damage can still be parried\n")
            }
            additionalExplanation?.let { builder.append("\n$it\n") }
            if (additional.isEmpty()) return builder.toString()
            builder.append("\nbase: $baseDmg\n")
            additional.forEach { (icon, dmg) ->
                builder.append(if (dmg < 0) "" else "+")
                builder.append(dmg)
                builder.append("§§$icon§§\n")
            }
            return builder.toString()
        }

        fun buildIndicatorText(
            damage: Int?,
            data: EnemyActionData?,
            isPiercing: Boolean,
            additionalFn: (Int, EnemyActionData) -> List<Pair<String, Int>>
        ): String {
            damage ?: return ""
            data ?: return ""
            val additional = additionalFn(damage, data).sumOf { it.second }
            return when {
                additional > 0 -> "$damage\$enemyDamageIncrease\$ +$additional\$enemyDamageIncrease\$"
                additional < 0 -> "$damage\$enemyDamageDecrease\$ $additional\$enemyDamageDecrease\$"
                else -> damage.toString()
            }
        }
    }

    class DamagePlayer(
        val min: Int, val max: Int,
        val isPiercing: Boolean,
        data: EnemyActionData?
    ) : EnemyAction(data), DamageAction {

        private var damage: Int? = null

        override val defaultTitle: String = "Attack"
        override val defaultIcon: ResourceHandle = "damage_icon"

        override val defaultDescription: String
            get() = buildDefaultDescription(damage, data, isPiercing, null, ::getAdditionalDamage)

        override val indicatorText: String
            get() = buildIndicatorText(damage, data, isPiercing, ::getAdditionalDamage)

        val parryResult: Promise<Int> = Promise()

        override val isSpecial: Boolean = false

        override fun onSelected(
            enemy: Enemy,
            controller: GameController
        ) {
            requireNull(damage) { "Cant reuse EnemyActions" }
            requireNotNull(data) { "EnemyAction must be copied with appropriate data before it can be used" }
            val baseDamage = (min..max).random(controller.random)
            damage = (baseDamage * data.difficulty).toInt()
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            val originalDamage = damage!!
            val additional = getAdditionalDamage(originalDamage, data!!).sumOf { it.second }
            val damage = originalDamage + additional
            val texts: (remainingDamage: Int) -> Pair<String, String> = { remainingDamage ->
                "Parrying will let $remainingDamage damage through" to
                "Passing will let $damage damage through"
            }
            include(controller.askParryTimeline(enemy, damage, parryResult, texts))
            later {
                val result = parryResult.getOrError()
                if (result != 0) include(controller.enemyAttackTimeline(result, enemy, isPiercing))
            }
        } }

        override fun copy(data: EnemyActionData?) = DamagePlayer(min, max, isPiercing, data)
    }

    class DamageHybrid(
        min: Int, max: Int,
        isPiercing: Boolean,
        private val hybridAction: EnemyAction,
        data: EnemyActionData?
    ) : EnemyAction(data) {

        private val damageAction = DamagePlayer(min, max, isPiercing, data)

        override val defaultTitle: String = "Attack and ${hybridAction.title}"

        override val defaultDescription: String
            get() = """
                The enemy performs two actions:
                 
                
                ${damageAction.description}
                
                ${hybridAction.description}                
            """.trimIndent()

        override val defaultIcon: ResourceHandle = ""
        override val indicatorText: String = ""

        override fun onSelected(enemy: Enemy, controller: GameController) {
            damageAction.onSelected(enemy, controller)
            hybridAction.onSelected(enemy, controller)
        }

        override fun onShow(enemy: Enemy, controller: GameController) {
            damageAction.onShow(enemy, controller)
            hybridAction.onShow(enemy, controller)
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline {
            include(damageAction.getTimeline(enemy, controller))
            include(hybridAction.getTimeline(enemy, controller))
        }

        context(creator: ScreenCreator, parent: CustomBox)
        override fun buildShownActionIndicator(): Unit = with(creator) { with(parent) {
            image {
                backgroundHandle = damageAction.defaultIcon
                width = 45f
                height = 45f
            }
            horizontalSpacer(2f)
            group {
                height = 40f
                backgroundHandle = "wood_box"
                touchable = Touchable.disabled
                var curText: String? = damageAction.indicatorText
                val label = advancedText("roadgeek", Colors.FortyWhite, 23) {
                    relativeHeight(58f)
                    setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
                    centerX()
                    centerY()
                    wrap = false
                    touchable = Touchable.disabled
                    syncWidth()
                }
                isVisible = curText != null && curText != ""
                onLayoutAndNow { width = (label.width + 25).coerceAtLeast(40f) }
                onUpdate {
                    val newText = damageAction.indicatorText
                    if (newText == curText) return@onUpdate
                    isVisible = curText != null && curText != ""
                    curText = newText
                    label.setRawText(curText, DetailDescriptionHandler.allTextEffects)
                }
            }

            horizontalSpacer(8f)

            image {
                backgroundHandle = data?.overrideIcon ?: hybridAction.defaultIcon
                width = 45f
                height = 45f
            }
            if (hybridAction.hasIndicatorText) horizontalSpacer(2f)
            if (hybridAction.hasIndicatorText) group {
                height = 40f
                backgroundHandle = "wood_box"
                touchable = Touchable.disabled
                var curText: String? = hybridAction.indicatorText
                val label = advancedText("roadgeek", Colors.FortyWhite, 23) {
                    relativeHeight(58f)
                    setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
                    centerX()
                    centerY()
                    wrap = false
                    touchable = Touchable.disabled
                    syncWidth()
                }
                isVisible = curText != null && curText != ""
                onLayoutAndNow { width = (label.width + 25).coerceAtLeast(40f) }
                onUpdate {
                    val newText = hybridAction.indicatorText
                    if (newText == curText) return@onUpdate
                    isVisible = curText != null && curText != ""
                    curText = newText
                    label.setRawText(curText, DetailDescriptionHandler.allTextEffects)
                }
            }
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = DamageHybrid(
            damageAction.min, damageAction.max,
            damageAction.isPiercing,
            hybridAction.copy(data),
            data
        )
    }

    class DamageCombo(
        min: Int, max: Int,
        isPiercing: Boolean,
        private val comboAction: EnemyAction,
        data: EnemyActionData?
    ) : EnemyAction(data) {

        private val damageAction = DamagePlayer(min, max, isPiercing, data)

        override val defaultTitle: String = "Attack combined with ${comboAction.title}"

        override val defaultDescription: String
            get() = """        
                ${damageAction.description}
                 
                If the damage is not parried completely, the following action will be performed:
                 
                 
                ${comboAction.description}                
            """.trimIndent()

        override val defaultIcon: ResourceHandle = ""
        override val indicatorText: String = ""

        override fun onSelected(enemy: Enemy, controller: GameController) {
            damageAction.onSelected(enemy, controller)
            comboAction.onSelected(enemy, controller)
        }

        override fun onShow(enemy: Enemy, controller: GameController) {
            damageAction.onShow(enemy, controller)
            comboAction.onShow(enemy, controller)
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline {
            include(damageAction.getTimeline(enemy, controller))
            later {
                val parryResult = damageAction.parryResult.getOrError()
                if (parryResult == 0) return@later
                include(comboAction.getTimeline(enemy, controller))
            }
        }

        context(creator: ScreenCreator, parent: CustomBox)
        override fun buildShownActionIndicator(): Unit = with(creator) { with(parent) {
            box {
                flexDirection = FlexDirection.COLUMN
                relativeWidth(100f)
                relativeHeight(100f)

                box {
                    flexDirection = FlexDirection.ROW
                    relativeWidth(100f)
                    relativeHeight(50f)
                    horizontalAlign = CustomAlign.CENTER

                    image {
                        backgroundHandle = damageAction.defaultIcon
                        width = 40f
                        height = 40f
                    }
                    horizontalSpacer(2f)
                    group {
                        height = 40f
                        backgroundHandle = "wood_box"
                        touchable = Touchable.disabled
                        var curText: String? = damageAction.indicatorText
                        val label = advancedText("roadgeek", Colors.FortyWhite, 23) {
                            relativeHeight(58f)
                            setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
                            centerX()
                            centerY()
                            wrap = false
                            touchable = Touchable.disabled
                            syncWidth()
                        }
                        isVisible = curText != null && curText != ""
                        onLayoutAndNow { width = (label.width + 25).coerceAtLeast(40f) }
                        onUpdate {
                            val newText = damageAction.indicatorText
                            if (newText == curText) return@onUpdate
                            isVisible = curText != null && curText != ""
                            curText = newText
                            label.setRawText(curText, DetailDescriptionHandler.allTextEffects)
                        }
                    }
                }

                box {
                    flexDirection = FlexDirection.ROW
                    relativeWidth(100f)
                    relativeHeight(50f)
                    horizontalAlign = CustomAlign.CENTER

                    image {
                        backgroundHandle = data?.overrideIcon ?: comboAction.defaultIcon
                        width = 40f
                        height = 40f
                    }
                    if (comboAction.hasIndicatorText) horizontalSpacer(2f)
                    if (comboAction.hasIndicatorText) group {
                        height = 40f
                        backgroundHandle = "wood_box"
                        touchable = Touchable.disabled
                        var curText: String? = comboAction.indicatorText
                        val label = advancedText("roadgeek", Colors.FortyWhite, 23) {
                            relativeHeight(58f)
                            setRawText(curText ?: "", DetailDescriptionHandler.allTextEffects)
                            centerX()
                            centerY()
                            wrap = false
                            touchable = Touchable.disabled
                            syncWidth()
                        }
                        isVisible = curText != null && curText != ""
                        onLayoutAndNow { width = (label.width + 25).coerceAtLeast(40f) }
                        onUpdate {
                            val newText = comboAction.indicatorText
                            if (newText == curText) return@onUpdate
                            isVisible = curText != null && curText != ""
                            curText = newText
                            label.setRawText(curText, DetailDescriptionHandler.allTextEffects)
                        }
                    }
                }
            }
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = DamageCombo(
            damageAction.min, damageAction.max,
            damageAction.isPiercing,
            comboAction.copy(data),
            data
        )

    }

    class DamagePlayerVariable(
        val damage: EnemyActionValue,
        val isPiercing: Boolean,
        val additionalExplanation: String?,
        data: EnemyActionData?
    ) : EnemyAction(data), DamageAction {

        override val defaultTitle: String = "Attack"
        override val defaultIcon: ResourceHandle = "damage_icon"

        override val isSpecial: Boolean = false

        override val defaultDescription: String
            get() = data?.let { data ->
                buildDefaultDescription(
                    damage(data.enemy, data.controller),
                    data,
                    isPiercing,
                    additionalExplanation,
                    ::getAdditionalDamage
                )
            } ?: ""

        override val indicatorText: String
            get() = data?.let { data ->
                buildIndicatorText(
                    damage(data.enemy, data.controller),
                    data,
                    isPiercing,
                    ::getAdditionalDamage
                )
            } ?: ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            requireNotNull(data)
            val originalDamage = damage(data.enemy, data.controller)
            val additional = getAdditionalDamage(originalDamage, data).sumOf { it.second }
            val damage = originalDamage + additional
            val parryResult = Promise<Int>()
            val texts: (remainingDamage: Int) -> Pair<String, String> = { remainingDamage ->
                "Parrying will let $remainingDamage damage through" to
                "Passing will let $damage damage through"
            }
            include(controller.askParryTimeline(enemy, damage, parryResult, texts))
            later {
                val result = parryResult.getOrError()
                if (result != 0) include(controller.enemyAttackTimeline(result, enemy, isPiercing))
            }
        } }

        override fun copy(data: EnemyActionData?) =
            DamagePlayerVariable(damage, isPiercing, additionalExplanation, data)
    }

    class ApplyCover(val min: Int, val max: Int, data: EnemyActionData?) : EnemyAction(data) {

        private var cover: Int? = null

        override val isSpecial: Boolean = false

        override val defaultTitle: String = "Shield"

        override val defaultDescription: String
            get() = cover?.let { "The Enemy gives itself $cover cover" } ?: ""

        override val defaultIcon: ResourceHandle = "cover_icon"

        override val indicatorText: String
            get() = cover?.toString() ?: ""

        override fun onSelected(
            enemy: Enemy,
            controller: GameController
        ) {
            requireNull(cover) { "Cant reuse EnemyActions" }
            requireNotNull(data)
            cover = (min..max).random(data.controller.random)
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            val shield = cover
            requireNotNull(shield)
            requireNotNull(data)
            include(data.enemy.addCoverTimeline(shield))
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = ApplyCover(min, max, data)
    }

    class ParryableBurning(val min: Int, val max: Int, data: EnemyActionData?) : EnemyAction(data) {

        private var burningValue: Int? = null

        override val defaultTitle: String = "Burning"

        override val defaultDescription: String
            get() = burningValue?.let { value ->
                $$"""
                The Enemy will give you $status$BURNING$status$ ($$value).
                
                However, you will be given the chance to parry, reducing the parameter value of the Statuseffect.
                """.trimIndent()
            } ?: ""

        override val defaultIcon: ResourceHandle = "parryable_burning_icon"

        override val indicatorText: String
            get() = burningValue?.toString() ?: ""

        override fun onSelected(
            enemy: Enemy,
            controller: GameController
        ) {
            requireNull(burningValue) { "Cant reuse EnemyActions" }
            requireNotNull(data)
            burningValue = ((min..max).random(controller.random) * data.difficulty).toInt()
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            requireNotNull(data)
            val burningValue = burningValue
            requireNotNull(burningValue)
            val result = Promise<Int>()
            val texts: (remaining: Int) -> Pair<String, String> = { remaining ->
                "Parrying will result in Burning($remaining)" to
                "Passing will result in Burning($burningValue)"
            }
            include(controller.askParryTimeline(enemy, burningValue, result, texts))
            later {
                val newValue = result.getOrError()
                if (newValue <= 0) return@later
                val effect = BurningPlayer(newValue, 0.5f, continueForever = false, skipFirstRotation = false)
                include(controller.tryApplyStatusEffectToPlayerTimeline(effect))
            }
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = ParryableBurning(min, max, data)

    }

    class GivePlayerCard(val card: CardType, data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "You get a card!"

        override val defaultDescription: String
            get() = data?.let { data -> """
                The enemy will put a [${data.controller.titleOfCard(card)}] into you hand!
            """.trimIndent() } ?: ""

        override val defaultIcon: ResourceHandle = "unknown_icon"

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = controller.tryToPutCardsInHandTimeline(card)

        override fun copy(data: EnemyActionData?): EnemyAction = GivePlayerCard(card, data)
    }

    class GiveEffectSelf(val statusEffect: StatusEffectCreator, data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = ""
        override val defaultDescription: String = ""

        private val dummyStatusEffect: StatusEffect = statusEffect(null, null, false)

        override val defaultIcon: ResourceHandle
            get() = dummyStatusEffect.iconHandle

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline {
            val effect = statusEffect(controller, null, false)
            include(controller.tryApplyStatusEffectToEnemyTimeline(effect, enemy))
        }

        override fun copy(data: EnemyActionData?): EnemyAction = GiveEffectSelf(statusEffect, data)

    }

    class GivePlayerStatus(val statusEffect: StatusEffectCreator, data: EnemyActionData?) : EnemyAction(data) {

        private val dummyStatusEffect: StatusEffect =
            statusEffect(data?.controller, null, false)

        override val defaultTitle: String = ""
        override val defaultDescription: String
            get() = "The enemy gives you ${dummyStatusEffect.toDisplayString()}"

        override val defaultIcon: ResourceHandle
            get() = dummyStatusEffect.iconHandle

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline {
            val effect = statusEffect(controller, null, false)
            include(controller.tryApplyStatusEffectToPlayerTimeline(effect))
        }

        override fun copy(data: EnemyActionData?): EnemyAction = GivePlayerStatus(statusEffect, data)
    }

    class BewitchedLeftRight(data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = ""
        override val defaultDescription: String = ""

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        private var isRight: Boolean? = null

        override val defaultIcon: ResourceHandle = when (isRight) {
            null -> "unknown_icon"
            true -> "bewitched_right_icon"
            false -> "bewitched_left_icon"
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            val rotations = controller.revolverRotationCountInTurn
            val rotation = if (rotations % 2 == 0) {
                isRight = true
                RevolverRotation.Right(1)
            } else {
                isRight = false
                RevolverRotation.Left(1)
            }
            include(controller.rotateRevolverTimeline(rotation))
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = BewitchedLeftRight(data)

    }

    class PoisonFangs(val factor: Int, data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "Poison Fangs"
        override val defaultDescription: String =
            $$"You get $status$POISON$status$ ($$factor) for every bullet in the revolver"

        override val defaultIcon: ResourceHandle = "poison_fangs_icon"

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            val poisonAmount = controller.cardsInRevolver().size * factor
            if (poisonAmount <= 0) return@later
            val poison = Poison(poisonAmount)
            include(controller.tryApplyStatusEffectToPlayerTimeline(poison))
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = PoisonFangs(factor, data)
    }

    class ParryablePoison(val min: Int, val max: Int, data: EnemyActionData?) : EnemyAction(data) {

        private var poisonValue: Int? = null

        override val defaultTitle: String = "Poison"

        override val defaultDescription: String
            get() = poisonValue?.let { value ->
                $$"""
                The Enemy will give you $status$Poison$status$ ($$value).
                
                However, you will be given the chance to parry, reducing the parameter value of the Statuseffect.
                """.trimIndent()
            } ?: ""

        override val defaultIcon: ResourceHandle = "parryable_poison_icon"

        override val indicatorText: String
            get() = poisonValue?.toString() ?: ""

        override fun onSelected(
            enemy: Enemy,
            controller: GameController
        ) {
            requireNull(poisonValue) { "Cant reuse EnemyActions" }
            requireNotNull(data)
            poisonValue = ((min..max).random(controller.random) * data.difficulty).toInt()
        }

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.timeline { later {
            requireNotNull(data)
            val poisonValue = poisonValue
            requireNotNull(poisonValue)
            val result = Promise<Int>()
            val texts: (remaining: Int) -> Pair<String, String> = { remaining ->
                "Parrying will result in Poison($remaining)" to
                        "Passing will result in Poison($poisonValue)"
            }
            include(controller.askParryTimeline(enemy, poisonValue, result, texts))
            later {
                val newValue = result.getOrError()
                if (newValue <= 0) return@later
                val effect = Poison(newValue)
                include(controller.tryApplyStatusEffectToPlayerTimeline(effect))
            }
        } }

        override fun copy(data: EnemyActionData?): EnemyAction = ParryablePoison(min, max, data)

    }

    class WithoutAHeart(data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "Without a heart"
        override val defaultDescription: String = "two random bullets in the players hand get their dmg values halved"
        override val defaultIcon: ResourceHandle = "without_a_heart_icon"

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.later {
            val allCards = controller.cardsInHand.toMutableList()
            allCards.shuffle(controller.random)
            val selectedCards = mutableListOf<Card>()
            if (allCards.isNotEmpty()) selectedCards.add(allCards.removeLast())
            if (allCards.isNotEmpty()) selectedCards.add(allCards.removeLast())
            if (selectedCards.isEmpty()) return@later
            selectedCards
                .map { halfDamageTimeline(it, controller) }
                .collectTimeline()
                .let { include(it) }
        }

        private fun halfDamageTimeline(card: Card, controller: GameController): Timeline = Timeline.later {
            val prevCoords = card.presentation.position().cpy()
            include(card.presentation.animateToTriggerPosition(controller, false, controller.afterlife.isOpen))
            delay(200)
            action {
                val modifier = CardDamageModifier(
                    damageMultiplier = 0.5f,
                    data = CardModifierData("Without a heart")
                )
                card.addDamageModifier(modifier, controller)
            }
            delay(200)
            include(card.presentation.animateBack(controller, prevCoords))
        }

        override fun copy(data: EnemyActionData?): EnemyAction = WithoutAHeart(data)

    }

    class TargetMarked(val amount: Int, data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "Target Marked"

        override val defaultDescription: String = """
            The enemy marks ${amount.pluralS("card")} in the hand    
        """.trimIndent()

        override val defaultIcon: ResourceHandle = "target_marked_icon"
        override val indicatorText: String = amount.toString()

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.later {
            val cards = controller
                .cardsInHand
                .filter { !it.isMarked }
                .shuffled()
            cards.take(amount).forEach {
                include(it.mark(controller))
            }
        }

        override fun copy(data: EnemyActionData?): EnemyAction = TargetMarked(amount, data)
    }

    class TargetEliminated(data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "Target Eliminated"

        override val defaultDescription: String = "Put all marked cards under the stack."

        override val defaultIcon: ResourceHandle = "target_eliminated_icon"

        override val hasIndicatorText: Boolean = false
        override val indicatorText: String = ""

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.later {
            val markedCards = controller
                .allCards
                .filter { it.isMarked }
            markedCards.forEach { card -> later {
                when (card.zone) {
                    Zone.REVOLVER -> include(controller.putCardFromRevolverUnderTheStackTimeline(card))
                    Zone.HAND -> include(controller.putCardFromHandUnderTheStackTimeline(card))
                    Zone.DISCARD -> include(controller.putCardFromDiscardPileUnderStackTimeline(card))
                    else -> {}
                }
            } }
        }

        override fun copy(data: EnemyActionData?): EnemyAction = TargetEliminated(data)
    }

    class MoonBlessing(private val healAmount: Int, data: EnemyActionData?) : EnemyAction(data) {

        override val defaultTitle: String = "Moon Blessing"
        override val defaultDescription: String = "Heal other enemies by $healAmount"
        override val defaultIcon: ResourceHandle = "moon_blessing_icon"
        override val indicatorText: String = healAmount.toString()

        override fun getTimeline(
            enemy: Enemy,
            controller: GameController
        ): Timeline = Timeline.later {
            controller.activeEnemies.forEach { otherEnemy ->
                if (otherEnemy === enemy) return@forEach
                include(controller.healEnemy(otherEnemy, healAmount))
            }
        }

        override fun copy(data: EnemyActionData?): EnemyAction = MoonBlessing(healAmount, data)
    }

    data class EnemyActionData(
        val isHidden: Boolean,
        val difficulty: Double,
        val enemy: Enemy,
        val controller: GameController,
        val overrideTitle: String? = null,
        val overrideDescription: String? = null,
        val overrideIcon: ResourceHandle? = null,
        val overrideSecondaryIcon: ResourceHandle? = null,
    )
}

typealias EnemyActionValue = (enemy: Enemy, controller: GameController) -> Int
typealias EnemyPredicate = (enemy: Enemy, controller: GameController) -> Boolean


sealed class NextEnemyAction {

    data object None : NextEnemyAction()

    class ShownEnemyAction(val action: EnemyAction) : NextEnemyAction()

    class HiddenEnemyAction(val action: EnemyAction) : NextEnemyAction()

}
