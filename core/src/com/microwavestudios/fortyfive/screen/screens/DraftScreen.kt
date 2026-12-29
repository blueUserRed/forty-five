package com.microwavestudios.fortyfive.screen.screens

import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.utils.viewport.FitViewport
import com.badlogic.gdx.utils.viewport.Viewport
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.animation.scaleAbstractProperty
import com.microwavestudios.fortyfive.game.Talisman
import com.microwavestudios.fortyfive.game.card.Card
import com.microwavestudios.fortyfive.game.card.CardActor
import com.microwavestudios.fortyfive.game.card.CardPresentation
import com.microwavestudios.fortyfive.game.card.CardPrototype
import com.microwavestudios.fortyfive.game.card.CardType
import com.microwavestudios.fortyfive.game.card.RandomCardSelection
import com.microwavestudios.fortyfive.game.controller.EncounterContext
import com.microwavestudios.fortyfive.game.enemy.Enemy
import com.microwavestudios.fortyfive.keyInput.GameInputs
import com.microwavestudios.fortyfive.keyInput.KeyboardFocusable
import com.microwavestudios.fortyfive.profile.IProfile
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.run.Encounter
import com.microwavestudios.fortyfive.screen.BakedDropShadow
import com.microwavestudios.fortyfive.screen.ScreenController
import com.microwavestudios.fortyfive.screen.ScreenManager
import com.microwavestudios.fortyfive.screen.actors.BounceOutAction
import com.microwavestudios.fortyfive.screen.actors.CustomAlign
import com.microwavestudios.fortyfive.screen.actors.FlexDirection
import com.microwavestudios.fortyfive.screen.actors.PropertyAction
import com.microwavestudios.fortyfive.screen.actors.setText
import com.microwavestudios.fortyfive.screen.screenBuilder.ScreenCreator
import com.microwavestudios.fortyfive.screen.screenController.BiomeBackgroundScreenController
import com.microwavestudios.fortyfive.utils.Colors
import com.microwavestudios.fortyfive.utils.EventPipeline
import com.microwavestudios.fortyfive.utils.Vector2
import com.microwavestudios.fortyfive.utils.alpha
import com.microwavestudios.fortyfive.utils.plus
import kotlin.random.Random
import kotlin.reflect.KClass

class DraftScreen : ScreenCreator() {

    override val name: String = "draftScreen"

    val worldWidth = 1600f
    val worldHeight = 900f

    override val viewport: Viewport = FitViewport(worldWidth, worldHeight)

    override val playAmbientSounds: Boolean = true

    override val background: String? = null

    override val transitions: Map<String, ScreenManager.ScreenTransition> = mapOf(
        name to noTransition(),
        "*" to fadeToBlackTransition(300)
    )

    private val context: EncounterContext by lazy { context() }

    private val events: EventPipeline = EventPipeline()

    private val profile: IProfile = FortyFive.profileManager.currentProfile!!

    private val random: Random = Random

    private var currentOptions: List<CardPrototype> = listOf()

    private val collectedDeck: MutableList<CardPrototype> = mutableListOf()

    override fun getRoot(): Group = newGroup {
        RandomCardSelection.allCardPrototypes

        width = worldWidth
        height = worldHeight
        x = 0f
        y = 0f

        box {
            backgroundHandle = "choose_card_cards_background"
            dropShadow = BakedDropShadow(
                backgroundHandle!!, screen,
                scaleX = 1.4f,
                scaleY = 1.6f
            )
            width = worldWidth * 0.5f
            height = worldHeight * 0.5f
            centerX()
            centerY()
            flexDirection = FlexDirection.COLUMN
            horizontalAlign = CustomAlign.CENTER
            verticalAlign = CustomAlign.SPACE_AROUND

            label("red wing", "Pick card!", Colors.BrightYellow, 38) {
                events.watchFor<DisplayCardsEvent> {
                    setText("Pick a card! (${collectedDeck.size + 1}/$totalToDraw)")
                }
                syncDimensions()
            }
            box {
                height = 200f
                relativeWidth(100f)
                flexDirection = FlexDirection.ROW
                verticalAlign = CustomAlign.CENTER
                horizontalAlign = CustomAlign.SPACE_AROUND
                events.watchFor<DisplayCardsEvent> { (newCards) ->
                    clearChildren()
                    val cardActors = newCards.map { it.presentation.forceGetActor() }
                    var index = 0
                    allActors(cardActors) {
                        cardConfig(index)
                        index++
                    }
                }
            }
        }
        addDefaultOverlays(
            worldWidth, worldHeight,
            events,
            hasTutorial = false, hasBackpack = true, hasTitleScreen = false
        )
        events.watchFor<CardPickedEvent> { (_, index) ->
            collectedDeck.add(currentOptions[index])
            screen.afterMs(animDuration) {
                if (collectedDeck.size == totalToDraw) {
                    val context = createNewContext()
                    FortyFive.screenManager.appendScreen(EncounterScreen, context)
                    FortyFive.screenManager.screenFinished()
                } else {
                    displayNewCards()
                }
            }
        }
        displayNewCards()
    }

    private fun CardActor.cardConfig(index: Int) {
        squareDim(170f)
        originCenter()
        rotation = (index - 1) * -25f
        if (index == 1) logicalOffsetY = 35f
        touchable = Touchable.enabled
        keyboardFocusable = KeyboardFocusable.LEAF

        val duration = animDuration
        var pickable = true
        observeInputState(
            GameInputs.States.focused,
            { if (pickable) setScale(1.2f) },
            { if (pickable) setScale(1f) },
        )
        onInput(GameInputs.interact) {
            if (!pickable) return@onInput
            events.fire(CardPickedEvent(card, index))
            val action = PropertyAction(Float::class, this@cardConfig, scaleAbstractProperty(), 0f)
            action.interpolation = Interpolation.pow2Out
            action.duration = duration.toFloat() / 1000
            addAction(action)
        }
        events.watchFor<CardPickedEvent> { (pickedCard) ->
            pickable = false
            if (pickedCard === card) return@watchFor
            val baseVelocity = Vector2((index - 1) * 1500f, 1000f)
            val randomVelocity = Vector2(
                (random.nextFloat() - 0.5f) * 1000f,
                random.nextFloat() * 1000f
            )
            val action = BounceOutAction(
                initialVelocity = baseVelocity + randomVelocity,
                initialAngularVelocity = (random.nextFloat() - 0.5f) * 120f,
                force = Vector2(0f, -4000f),
                angularForce = random.nextFloat() * 50f,
                duration = duration
            )
            val alphaAction = PropertyAction(
                Float::class, this, this::alpha, 0f
            )
            alphaAction.duration = duration.toFloat() / 1000f
            addAction(alphaAction)
            addAction(action)
        }
    }

    override fun getScreenControllers(): List<ScreenController> = listOf(BiomeBackgroundScreenController(screen))

    private fun displayNewCards() {
        val biome = profile.currentMapSaver.currentMap.biome
        val difficulty = profile.currentMapSaver.currentMap.majorDifficulty
        val cardProtos = RandomCardSelection.getRandomCards(
            listOf(cardType),
            3,
            biome,
            difficulty,
            random,
            unique = true,
            forDeck = collectedDeck
        )
        val cards = cardProtos.map { proto ->
            val type = CardType(proto.namespace, proto.simpleName, null)
            val actor = proto.create(screen, type, CardPresentation.defaultProvider)
            screen.lifetime.tieDisposable(actor)
            actor
        }
        currentOptions = cardProtos
        events.fire(DisplayCardsEvent(cards))
    }

    private fun createNewContext(): EncounterContext = object : EncounterContext by context {

        override val forceCards: List<CardType> = collectedDeck.map { CardType(it.namespace, it.name, null) }
    }


    private data class DisplayCardsEvent(val newCards: List<Card>)
    private data class CardPickedEvent(val card: Card, val index: Int)

    companion object : ScreenManager.ScreenCreatorCompanion {
        override val creatorClass: KClass<out ScreenCreator> = DraftScreen::class

        const val cardType = "draft"
        const val totalToDraw = 14
        private const val animDuration = 400
    }
}
