package com.microwavestudios.fortyfive.game

import com.badlogic.gdx.utils.TimeUtils
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.audio.Theme
import com.microwavestudios.fortyfive.game.card.Card
import com.microwavestudios.fortyfive.game.card.CardCostModifier
import com.microwavestudios.fortyfive.game.card.CardDamageModifier
import com.microwavestudios.fortyfive.game.card.CardModifierData
import com.microwavestudios.fortyfive.game.card.CardType
import com.microwavestudios.fortyfive.game.card.GameSituation
import com.microwavestudios.fortyfive.game.card.RandomCardSelection
import com.microwavestudios.fortyfive.game.card.Trigger
import com.microwavestudios.fortyfive.game.card.TriggerInformation
import com.microwavestudios.fortyfive.game.controller.GameController
import com.microwavestudios.fortyfive.game.controller.GameControllerImpl
import com.microwavestudios.fortyfive.game.controller.GameControllerImpl.Zone
import com.microwavestudios.fortyfive.game.controller.RevolverRotation
import com.microwavestudios.fortyfive.game.enemy.NextEnemyAction
import com.microwavestudios.fortyfive.rendering.BetterShader
import com.microwavestudios.fortyfive.resources.ResourceBorrower
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.screen.RenderableScreen
import com.microwavestudios.fortyfive.utils.Timeline
import kotlin.math.max
import kotlin.math.roundToInt

abstract class EncounterBehaviour {

    object NoStatusEffects : EncounterBehaviour() {

        override fun shouldApplyStatusEffects(): Boolean = false
    }


    object NoRevolverRotation : EncounterBehaviour() {
        override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = RevolverRotation.None
        override fun disableEverlasting(): Boolean = true
    }

    object MirrorRevolverRotations : EncounterBehaviour() {

        override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = when (rotation) {
            is RevolverRotation.Right -> RevolverRotation.Left(rotation.amount)
            is RevolverRotation.Left -> RevolverRotation.Right(rotation.amount)
            else -> rotation
        }
    }

    object Lookalike : EncounterBehaviour() {

        override fun executeAfterBulletWasPlacedInRevolver(
            card: Card,
            controller: GameController
        ): Timeline = controller.tryToPutCardsInHandTimeline(card.type)
    }

    class Moist(val sourceName: String) : EncounterBehaviour() {

        override fun executeAfterBulletWasPlacedInRevolver(
            card: Card,
            controller: GameController
        ): Timeline = Timeline.timeline {
            val rotationTransformer = { old: CardDamageModifier, triggerInformation: TriggerInformation -> CardDamageModifier(
                damage = old.damage - (triggerInformation.multiplier ?: 1),
                data = CardModifierData(
                    source = old.data.source,
                    validityChecker = old.data.validityChecker,
                ),
                transformers = old.transformers
            )}
            val modifier = CardDamageModifier(
                damage = 0,
                data = CardModifierData(
                    source = sourceName,
                    validityChecker = { _, _, _ -> card.inZone(Zone.REVOLVER) },
                ),
                transformers = listOf(
                    Trigger.triggerForSituation<GameSituation.RevolverRotation>() to rotationTransformer
                )
            )
            card.addDamageModifier(modifier, controller)
        }
    }

    class SteelNerves : EncounterBehaviour() {

        private var baseTime: Long = -1
        private var lastDigit: Int = -1

        override fun onStart(controller: GameController) {
            controller.gameEvents.fire(GameControllerImpl.Events.SteelNervesCountdown(10))
        }

        override fun update(controller: GameController) {
            if (baseTime == -1L) return

            if (controller.playerLost || controller.hasWon) {
                baseTime = -1L
            }

            val now = TimeUtils.millis()
            val diff = max(10 - ((now - baseTime).toDouble() / 1000.0).roundToInt(), 0)
            if (diff != lastDigit) {
                lastDigit = diff
                controller.gameEvents.fire(GameControllerImpl.Events.SteelNervesCountdown(diff))
            }
            if (now - baseTime < 10_000) return
            if (controller.isUIFrozen) return
            baseTime = -1
            controller.shoot()
        }

        override fun executeAfterRevolverWasShot(card: Card?, controller: GameController): Timeline = Timeline.timeline {
            action {
                baseTime = TimeUtils.millis()
                lastDigit = 10
            }
        }

        override fun executeOnEndTurn(): Timeline = Timeline.timeline {
            action {
                baseTime = -1
            }
        }

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.timeline {
            action {
                baseTime = TimeUtils.millis()
                lastDigit = 10
            }
        }
    }

    class DrawMoreCards(val amount: Int) : EncounterBehaviour() {
        override fun additionalCardsToDrawInSpecialDraw(): Int = amount
        override fun additionalCardsToDrawInNormalDraw(): Int = amount
    }

    class ChangeBulletCost(val costChange: Int, val sourceName: String) : EncounterBehaviour() {

        override fun initBullet(card: Card, controller: GameController) {
            card.addCostModifier(
                CardCostModifier(
                    data = CardModifierData(
                        source = sourceName,
                        keepActive = true
                    ),
                    costChange = costChange,
                )
            )
        }
    }

    class ShootingRevolverCostsReserves(val cost: Int) : EncounterBehaviour() {

        override fun canShootRevolver(controller: GameController): Boolean {
            return controller.curReserves >= cost
        }

        override fun executeAfterRevolverWasShot(card: Card?, controller: GameController): Timeline = Timeline.timeline {
            controller.tryPay(cost)
        }
    }

    object BulletSkipping : EncounterBehaviour() {

        override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation =
            rotation.withAmount(rotation.amount * 2)
    }

    object Sacrifice : EncounterBehaviour() {

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.timeline {
            later {
                val selector = SelectorFactory.getCardInRevolverSelector(controller, "Select bullet to destroy")
                val promise = selector.startSelect()
                waitForPromise(promise)
                later {
                    val result = promise.getOrNull()
                    if (result != null) include(controller.destroyCardTimeline(result))
                }
            }
        }
    }

    object SorryNotSorry : EncounterBehaviour() {

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.timeline {
            later {
                controller.cardsInRevolver().randomOrNull(controller.random)?.let {
                    include(controller.bounceBulletTimeline(it))
                }
            }
        }
    }

    object Confused : EncounterBehaviour() {

        override fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = RevolverRotation.None

        override fun executeAfterBulletWasPlacedInRevolver(
            card: Card,
            controller: GameController
        ): Timeline = Timeline.timeline {
            includeLater({
                controller.rotateRevolverTimeline(
                    card.getRotationDirection(controller),
                    ignoreEncounterModifiers = true
                )
            })
        }

        override fun disableEverlasting(): Boolean = true
    }

    class ChangeDamageOfAllBullets(val change: Int, val source: String) : EncounterBehaviour() {

        override fun initBullet(card: Card, controller: GameController) {
            val modifier = CardDamageModifier(
                damage = change,
                data = CardModifierData(
                    source = source,
                    keepActive = true
                )
            )
            card.addDamageModifier(modifier, controller)
        }
    }

    class AddCardsInInitialDraw(val additionalCards: Int) : EncounterBehaviour() {

        override fun additionalCardsToDrawInInitialDraw(): Int = additionalCards
    }

    class FieldRations(initialReserves: Int) : EncounterBehaviour() {

        private var currentReserves = initialReserves.coerceAtLeast(2)

        override fun executeOnEndTurn(): Timeline = Timeline.timeline {
            action { currentReserves = (currentReserves - 1).coerceAtLeast(2) }
        }

        override fun modifyReserves(
            controller: GameController,
            reserves: Int
        ): Int = currentReserves
    }

    class SleepingBag : EncounterBehaviour() {

        private var lastRevolverTurn = -1

        override fun executeAfterRevolverRotated(
            rotation: RevolverRotation,
            controller: GameController
        ): Timeline = Timeline.timeline {
            action { lastRevolverTurn = controller.turnCounter }
        }

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.timeline {
            val rotatedLastTurn = controller.turnCounter - 1 == lastRevolverTurn
            val target = (controller.screen as? RenderableScreen)?.namedActorOrNull("icon-sleepingBag")
            if (!rotatedLastTurn) controller.gainReserves(1, target?.let { { it } })
        }
    }

    object Lasso : EncounterBehaviour() {

        override fun onStart(controller: GameController) {
            controller.gameEvents.watchFor<GameControllerImpl.Events.CardChangeZoneEvent> { event ->
                if (event.before || event.newZone != Zone.REVOLVER) return@watchFor
                event.append { selectAndBounceBullet(controller, event) }
            }
        }

        private fun Timeline.TimelineBuilderDSL.selectAndBounceBullet(
            controller: GameController,
            event: GameControllerImpl.Events.CardChangeZoneEvent
        ) {
            val targetSelector = SelectorFactory.getCardInRevolverSelector(
                controller,
                "Choose bullet to return to your hand",
                predicate = { it != event.card }
            )
            val promise = targetSelector.startSelect()
            waitForPromise(promise)
            later {
                val card = promise.getOrNull() ?: return@later
                include(controller.bounceBulletTimeline(card))
            }
        }
    }

    class WintersGrace : EncounterBehaviour() {

        private var addFrozen = false

        override fun onStart(controller: GameController) {
            controller.gameEvents.watchFor<GameControllerImpl.Events.CardChangeZoneEvent> { event ->
                if (event.before || event.newZone != Zone.REVOLVER) return@watchFor
                event.append { later {
                    if (addFrozen) {
                        include(controller.tryApplyStatusEffectToPlayerTimeline(Frozen(1, false)))
                    }
                    addFrozen = !addFrozen
                } }
            }
        }
    }

    // veryyyyy specific
    object BonusReserveIfDeckHasAtLeast25Cards : EncounterBehaviour() {

        override fun modifyReserves(
            controller: GameController,
            reserves: Int
        ): Int {
            val profile = FortyFive.profileManager.currentProfile
            requireNotNull(profile) { "EncounterBehaviour used without active profile" }
            val deck = if (profile.isRunActive) profile.currentRunDeck!! else profile.currentCollectionDeck
            return if (deck.cards.size >= 25) reserves + 1 else reserves
        }
    }

    class PostProcessing(
        private val shaderHandle: ResourceHandle,
        private val necessary: Boolean
    ) : EncounterBehaviour(), ResourceBorrower {

        override fun onStart(controller: GameController) {
            controller.screen.afterMs(0) { doShader(controller) }
        }

        private fun doShader(controller: GameController) {
            val shader = FortyFive.resourceManager.request<BetterShader>(
                this, controller.screen.lifetime, shaderHandle
            )
            shader.then { shader ->
                if (FortyFive.currentScreen !== controller.screen) return@then
                FortyFive.currentRenderPipeline!!.addShaderPostProcessingStep(shader, necessary)
            }
        }
    }

    class OverrideTheme(private val theme: () -> Theme) : EncounterBehaviour() {

        override fun overrideTheme(): () -> Theme = theme
    }

    object Fog : EncounterBehaviour() {

        override fun modifyChosenEnemyAction(enemyAction: NextEnemyAction): NextEnemyAction = when (enemyAction) {
            is NextEnemyAction.ShownEnemyAction if (enemyAction.action.isSpecial) -> {
                NextEnemyAction.HiddenEnemyAction(enemyAction.action)
            }
            else -> enemyAction
        }
    }

    class MoneyForNothing : EncounterBehaviour() {

        private var lastRotationCounter: Int = 0

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.later {
            if (controller.turnCounter == 0) return@later
            val rotationCounter = controller.revolverRotationCounter
            val icon = (controller.screen as? RenderableScreen)
                ?.namedActorOrNull("encounter_modifier_display_MoneyForNothing")
                ?.let { { it } }
            if (lastRotationCounter == rotationCounter) controller.gainReserves(2, icon)
            lastRotationCounter = rotationCounter
        }
    }

    object Drunk : EncounterBehaviour() {

        override fun modifyDeck(deck: MutableList<Card>, controller: GameController) {
            val numSwaps = deck.size / 5
            val toSwap = deck.shuffled(controller.random).take(numSwaps * 2)
            repeat(numSwaps) { i ->
                // TODO: Descriptions broken, what about rotation direction / trait effects?
                val index = i * 2
                val first = toSwap[index]
                val second = toSwap[index + 1]
                val firstEffects = first.effects.toMutableList()
                val secondEffects = second.effects.toMutableList()
                first.clearEffects()
                second.clearEffects()
                first.addEffects(secondEffects)
                second.addEffects(firstEffects)
            }
        }
    }

    class SneakAttack : EncounterBehaviour() {

        private var isSneaky: Boolean = true

        override fun executeAfterRevolverWasShot(
            card: Card?,
            controller: GameController
        ): Timeline = Timeline.later {
            if (card != null) isSneaky = false
        }

        override fun modifyChosenEnemyAction(enemyAction: NextEnemyAction): NextEnemyAction {
            if (isSneaky) return NextEnemyAction.None
            return enemyAction
        }
    }

    object Unique : EncounterBehaviour() {

        override fun modifyDeck(deck: MutableList<Card>, controller: GameController) {
            val bulletType = CardType.fromString("bullet")
            val hadBullets = mutableSetOf<String>()
            deck.replaceAll { card ->
                val name = card.name
                if (name !in hadBullets) {
                    hadBullets.add(name)
                    return@replaceAll card
                }
                val bullet = controller.createCardFromType(bulletType)
                bullet
            }
        }
    }

    object Adventurous : EncounterBehaviour() {

        override fun executeOnPlayerTurnStart(controller: GameController): Timeline = Timeline.later {
            val profile = FortyFive.profileManager.currentProfile!!
            val cards = RandomCardSelection.getRandomCards(
                listOf("adventurous"),
                1,
                profile.currentMapSaver.currentMap.biome,
                controller.encounterContext.encounter.unadjustedMajorDifficulty,
                controller.random
            )
            val card = cards.firstOrNull() ?: return@later
            val timeline = controller.tryToPutCardsInHandTimeline(
                CardType(card.namespace, card.simpleName, null)
            )
            include(timeline)
        }
    }


    open fun update(controller: GameController) {}

    open fun onStart(controller: GameController) {}

    open fun executeOnEndTurn(): Timeline? = null

    open fun executeOnPlayerTurnStart(controller: GameController): Timeline? = null

    open fun modifyRevolverRotation(rotation: RevolverRotation): RevolverRotation = rotation

    open fun shouldApplyStatusEffects(): Boolean = true

    open fun disableEverlasting(): Boolean = false

    open fun executeAfterBulletWasPlacedInRevolver(card: Card, controller: GameController): Timeline? = null

    open fun executeAfterRevolverWasShot(card: Card?, controller: GameController): Timeline? = null

    open fun executeAfterRevolverRotated(rotation: RevolverRotation, controller: GameController): Timeline? = null

    open fun cardsInSpecialDrawMultiplier(): Float = 1f

    open fun cardsInNormalDrawMultiplier(): Float = 1f

    open fun additionalCardsToDrawInSpecialDraw(): Int = 0

    open fun additionalCardsToDrawInNormalDraw(): Int = 0

    open fun additionalCardsToDrawInInitialDraw(): Int = 0

    open fun initBullet(card: Card, controller: GameController) {}

    open fun canShootRevolver(controller: GameController): Boolean = true

    open fun modifyReserves(controller: GameController, reserves: Int): Int = reserves

    open fun modifyChosenEnemyAction(enemyAction: NextEnemyAction): NextEnemyAction = enemyAction

    open fun overrideTheme(): (() -> Theme)? = null

    open fun modifyDeck(deck: MutableList<Card>, controller: GameController) {}
}
