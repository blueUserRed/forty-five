package com.microwavestudios.fortyfive.screen.screenBuilder

import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.scenes.scene2d.Actor
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.plugin.ScreenBuilderExtensionPoint
import com.microwavestudios.fortyfive.rendering.DebugMenu
import com.microwavestudios.fortyfive.screen.RenderableScreen
import com.microwavestudios.fortyfive.screen.ScreenController

class FromKotlinScreenBuilder(val creator: ScreenCreator) : ScreenBuilder {

    override val name: String = creator.name

    private val namedActors: MutableMap<String, Actor> = mutableMapOf()

    private val commonDebugMenuPages: List<String> = listOf("Basic infos", "Screen/Input", "Card Textures", "Resources")

    override fun build(controllerContext: Any?, previousScreen: RenderableScreen?): RenderableScreen {
        val screen = RenderableScreen(
            name = name,
            viewport = creator.viewport,
            batch = SpriteBatch(),
            controllerContext = controllerContext,
            earlyRenderTasks = listOf({ creator.update() }),
            lateRenderTasks = listOf(),
            namedActors = namedActors,
            transitions = creator.transitions,
            screenBuilder = this,
            playAmbientSounds = creator.playAmbientSounds,
            doPostProcessing = creator.doPostProcessing
        )
        val debugMenuPages = commonDebugMenuPages + creator.debugMenuPages()
        val previousMenu = previousScreen?.debugMenu
        val debugMenu = if (previousMenu == null) {
            DebugMenu.fromNames(debugMenuPages)
        } else {
            previousMenu.newMenuWithPages(debugMenuPages)
        }
        screen.debugMenu = debugMenu
        creator.start(screen, controllerContext)
        val controllers = creator.getScreenControllers()
        controllers.forEach { it.preInit(controllerContext) }
        val root = creator.getRoot()
        doReplacements(controllers)
        screen.stage.root = root
        screen.background = creator.background
        controllers.forEach { screen.addScreenController(it) }
        return screen
    }

    private fun doReplacements(controllers: List<ScreenController>) {
        val context = ScreenBuilderExtensionPoint.ReplacementContext(controllers)
        val replacements = FortyFive
            .pluginManager
            .activePlugins
            .flatMap { it.screenBuilderExtensionPoints }
            .mapNotNull { it.replacements(name, context) }
            .flatMap { it.entries }
        replacements.forEach { (toReplace, builder) ->
            replace(toReplace, builder = { orig -> builder(creator, orig) })
        }
    }

    private fun replace(name: String, builder: (original: Actor) -> Unit) {
        val toReplace = namedActors[name]
        requireNotNull(toReplace) { "Cant replace actor '$name', because no actor with that name exists" }
        val parent = toReplace.parent
        requireNotNull(parent) { "Cant replace actor '$name' because it is the root" }
        namedActors.remove(name)
        builder(toReplace)
        println(parent.removeActor(toReplace))
    }

}
