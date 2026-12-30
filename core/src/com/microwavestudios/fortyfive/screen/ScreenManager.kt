package com.microwavestudios.fortyfive.screen

import com.badlogic.gdx.Gdx
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.rendering.RenderPipeline
import com.microwavestudios.fortyfive.screen.ScreenManager.Companion.builderFromClass
import com.microwavestudios.fortyfive.screen.ScreenManager.ScreenCreatorCompanion
import com.microwavestudios.fortyfive.screen.screenBuilder.FromKotlinScreenBuilder
import com.microwavestudios.fortyfive.screen.screenBuilder.ScreenBuilder
import com.microwavestudios.fortyfive.screen.screenBuilder.ScreenCreator
import com.microwavestudios.fortyfive.utils.Timeline
import kotlin.reflect.KClass
import kotlin.reflect.KVisibility
import kotlin.system.measureTimeMillis

/**
 * manages what screen is active and which screen comes next
 *
 * The ScreenManager maintains a list of screens that should be shown after the
 * current screen finishes. Screens can be added to the list via the [appendScreen]
 * and [ensureNextScreen] functions. There are also functions available that allow
 * adding an entire [ScreenChain], which itself is a list of screens. If
 * [screenFinished] is then called, the ScreenManager will transition to the next
 * screen in the list. If the list is empty, the current base screen will be chosen
 * instead. The base screen is typically either the title or the map screen.
 */
class ScreenManager(
    private var baseScreen: Pair<() -> ScreenBuilder, Any?>
) {

    private val chain: ScreenChain = ScreenChain(listOf())

    private val timeline: Timeline = Timeline().also { it.startTimeline() }

    private var overrideTransition: ScreenTransition? = null

    constructor(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) : this(
        { FromKotlinScreenBuilder(creatorFromClass(creatorCompanion.creatorClass)) } to context
    )

    fun overrideNextTransition(transition: ScreenTransition) {
        overrideTransition = transition
    }

    fun newBaseScreen(screenBuilder: () -> ScreenBuilder, context: Any? = null) {
        FortyFive.logger.debug(logTag, "new base screen")
        baseScreen = screenBuilder to context
    }

    fun newBaseScreen(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) {
        val className = creatorCompanion.creatorClass.simpleName
        FortyFive.logger.debug(logTag, "new base screen: $className")
        baseScreen = {
            val creator = creatorFromClass(creatorCompanion.creatorClass)
            FromKotlinScreenBuilder(creator)
        } to context
    }

    /**
     * starts the screen transition
     */
    fun screenFinished() {
        val next = chain.next() ?: (baseScreen.first() to baseScreen.second)
        FortyFive.logger.debug(logTag, "screenFinished called; new screen: ${next.first.name}")
        changeToScreen(next.first, next.second)
    }

    /**
     * appends a screen to the end of the list of screens (see [ScreenManager])
     */
    fun appendScreen(screenBuilder: ScreenBuilder, context: Any? = null) {
        FortyFive.logger.debug(logTag, "screen appended: ${screenBuilder.name}")
        chain.append(screenBuilder, context)
    }

    /**
     * appends a screen to the end of the list of screens (see [ScreenManager])
     */
    fun appendScreen(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) {
        FortyFive.logger.debug(logTag, "screen appended: ${creatorCompanion.creatorClass.simpleName}")
        chain.append(creatorCompanion.toBuilder(), context)
    }

    /**
     * appends multiple screens to the end of the list of screens (see [ScreenManager])
     */
    fun appendScreens(screenChain: ScreenChain) {
        FortyFive.logger.debug(logTag, "screens appended: $screenChain")
        chain.append(screenChain)
    }

    /**
     * add a screen to the start of the list of screens (see [ScreenManager])
     */
    fun ensureNextScreen(screenBuilder: ScreenBuilder, context: Any? = null) {
        FortyFive.logger.debug(logTag, "ensure next screen: ${screenBuilder.name}")
        chain.pushScreenToFront(screenBuilder, context)
    }

    /**
     * add a screen to the start of the list of screens (see [ScreenManager])
     */
    fun ensureNextScreen(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) {
        FortyFive.logger.debug(logTag, "ensure next screen: ${creatorCompanion.creatorClass.simpleName}")
        chain.pushScreenToFront(creatorCompanion.toBuilder(), context)
    }

    /**
     * add multiple screens to the start of the list of screens (see [ScreenManager])
     */
    fun ensureNextScreens(screenChain: ScreenChain) {
        FortyFive.logger.debug(logTag, "ensure next screens: $screenChain")
        chain.pushScreensToFront(screenChain)
    }

    fun update() {
        timeline.updateTimeline()
    }

    private var inScreenTransition: Boolean = false
    private var nextScreen: RenderableScreen? = null
    private var currentScreen: RenderableScreen? = null

    private fun changeToScreen(screenBuilder: ScreenBuilder, context: Any?) = Gdx.app.postRunnable {
        if (inScreenTransition) {
            FortyFive.logger.warn(logTag, "didn't perform screen change because there is an ongoing screen transition")
            return@postRunnable
        }
        inScreenTransition = true
        val currentScreen = currentScreen
        val screen = screenBuilder.build(context, currentScreen)
        nextScreen = screen

        val transition =
            overrideTransition
            ?: currentScreen?.transitions[screenBuilder.name]
            ?: currentScreen?.transitions["*"]

        overrideTransition = null

        val timeline = Timeline.timeline {
            action {
                currentScreen?.transitionAway()
            }
            transition?.transitionAway?.let {
                include(it())
            }
            action {
                currentScreen?.dispose()
                this@ScreenManager.currentScreen = screen
                screen.enterState(RenderableScreen.transitionToScreenState)
                FortyFive.currentScreen = screen
                nextScreen = null
                if (FortyFive.currentRenderPipeline == null) {
                    FortyFive.useRenderPipeline(RenderPipeline(screen))
                } else {
                    FortyFive.currentRenderPipeline?.screenChanged(screen)
                }
                FortyFive.setScreen(screen)
            }
            transition?.transitionTo?.let {
                later { include(it()) }
            }
            action {
                screen.leaveState(RenderableScreen.transitionToScreenState)
                val profile = FortyFive.profileManager.currentProfile
                profile?.currentMapSaver?.currentMap?.invalidateCachedAssets()
                profile?.write()
                screen.active()
                inScreenTransition = false
            }
        }
        this.timeline.appendAction(timeline.asAction())
    }

    /**
     * see [com.microwavestudios.fortyfive.screen.ScreenManager]
     */
    class ScreenChain(screens: List<Pair<ScreenBuilder, Any?>>) {

        private val screens: MutableList<Pair<ScreenBuilder, Any?>> = screens.toMutableList()

        fun next(): Pair<ScreenBuilder, Any?>? = screens.removeFirstOrNull()

        fun append(builder: ScreenBuilder, context: Any? = null) {
            screens.add(builder to context)
        }

        fun append(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) {
            val creator = creatorFromClass(creatorCompanion.creatorClass)
            screens.add(FromKotlinScreenBuilder(creator) to context)
        }

        fun pushScreenToFront(builder: ScreenBuilder, context: Any? = null) {
            screens.add(0, builder to context)
        }

        fun pushScreenToFront(creatorCompanion: ScreenCreatorCompanion, context: Any? = null) {
            val creator = creatorFromClass(creatorCompanion.creatorClass)
            screens.add(0, FromKotlinScreenBuilder(creator) to context)
        }

        fun append(screenChain: ScreenChain) {
            screens.addAll(screenChain.screens)
            screenChain.screens.clear()
        }

        fun pushScreensToFront(screenChain: ScreenChain) {
            screens.addAll(0, screenChain.screens)
            screenChain.screens.clear()
        }

        override fun toString(): String = screens.joinToString(
            prefix = "[",
            postfix = "]",
            transform = { it.first.name },
            separator = ", "
        )
    }

    interface ScreenCreatorCompanion {
        val creatorClass: KClass<out ScreenCreator>
    }

    data class ScreenTransition(
        val transitionAway: (() -> Timeline)?,
        val transitionTo: (() -> Timeline)?,
    )

    companion object {

        private const val logTag = "ScreenManager"

        fun builderFromClass(creatorClass: KClass<out ScreenCreator>): ScreenBuilder {
            val creator = creatorFromClass(creatorClass)
            return FromKotlinScreenBuilder(creator)
        }

        private fun creatorFromClass(creatorClass: KClass<out ScreenCreator>): ScreenCreator {
            val constructor = creatorClass.constructors.find { constructor ->
                constructor.parameters.isEmpty() && constructor.visibility == KVisibility.PUBLIC
            }
            constructor ?: throw RuntimeException("ScreenCreator must have at least one constructor with no parameters")
            val creator = constructor.call() as ScreenCreator
            return creator
        }
    }
}

fun ScreenCreatorCompanion.toBuilder(): ScreenBuilder = builderFromClass(creatorClass)
