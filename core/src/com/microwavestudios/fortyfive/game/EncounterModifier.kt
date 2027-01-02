package com.microwavestudios.fortyfive.game

import com.microwavestudios.fortyfive.audio.Themes
import com.microwavestudios.fortyfive.config.ConfigFileManager
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.screen.screenBuilder.ScreenBuilder
import com.microwavestudios.fortyfive.screen.screens.DraftScreen
import com.microwavestudios.fortyfive.screen.toBuilder
import onj.value.OnjArray
import kotlin.collections.forEach
import kotlin.collections.map

sealed class EncounterModifier {

    abstract val difficultyChange: Float

    data object Rain : EncounterModifier() {
        override val displayName: String = "Rain"
        override val iconHandle: ResourceHandle = "encounter_modifier_rain_icon"
        override val description: String = "Status effects don't work."
        override val difficultyChange: Float = 0.2f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.NoStatusEffects)
    }

    data object Frost : EncounterModifier() {
        override val displayName: String = "Frost"
        override val iconHandle: ResourceHandle = "encounter_modifier_frost_icon"
        override val description: String = "The revolver doesn't turn. Everlasting doesn't work."
        override val difficultyChange: Float = 1f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.NoRevolverRotation)
    }

    data object BewitchedMist : EncounterModifier() {
        override val displayName: String = "Bewitched Mist"
        override val iconHandle: ResourceHandle = "encounter_modifier_bewitched_mist_icon"
        override val description: String = "Revolver rotations are inverted."
        override val difficultyChange: Float = -0.2f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.PostProcessing("bewitched_fog_shader", false),
            EncounterBehaviour.MirrorRevolverRotations,
        )
    }

    data object Moist : EncounterModifier() {
        override val displayName: String = "Moist"
        override val iconHandle: ResourceHandle = "encounter_modifier_moist_icon"
        override val description: String = "Every bullet in the revolver loses one damage every time it turns."
        override val difficultyChange: Float = 0.5f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.Moist("moist modifier"))
    }

    data object SteelNerves : EncounterModifier() {
        override val displayName: String = "Steel Nerves"
        override val iconHandle: ResourceHandle = "encounter_modifier_steel_nerves_icon"
        override val description: String = "The revolver shoots automatically every ten seconds."
        override val difficultyChange: Float = 0.5f
        override val isRt: Boolean = true

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.SteelNerves())
    }

    data object AnOfferYouCantRefuse : EncounterModifier() {
        override val displayName: String = "An Offer you can't refuse"
        override val iconHandle: ResourceHandle = "encounter_modifier_offer_you_cant_refuse_icon"
        override val description: String = "All bullets cost 1 less, but shooting the revolver costs 1 reserve."
        override val difficultyChange: Float = -0.35f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.ChangeBulletCost(-1, "An offer you cant refuse"),
            EncounterBehaviour.ShootingRevolverCostsReserves(1)
        )
    }

    data object BulletSkipping : EncounterModifier() {
        override val displayName: String = "Bullet Skipping"
        override val iconHandle: ResourceHandle = "encounter_modifier_bullet_skipping_icon"
        override val description: String = "When a bullet shoots, it turns twice, skipping the slot in between."
        override val difficultyChange: Float = -0.2f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.BulletSkipping)
    }

    data object Sacrifice : EncounterModifier() {
        override val displayName: String = "Sacrifice"
        override val iconHandle: ResourceHandle = "encounter_modifier_sacrifice_icon"
        override val description: String = "At the beginning of every turn, destroy target bullet."
        override val difficultyChange: Float = 0.65f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.Sacrifice)
    }

    data object Confused : EncounterModifier() {
        override val displayName: String = "Confused"
        override val iconHandle: ResourceHandle = "encounter_modifier_confused_icon"
        override val description: String = "The revolver rotates when a card is placed down, not when it is shot. Everlasting doesn't work."
        override val difficultyChange: Float = 0.2f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.Confused)
    }

    data object Fog : EncounterModifier() {
        override val displayName: String = "Fog"
        override val iconHandle: ResourceHandle = "encounter_modifier_fog_icon"
        override val description: String = "All special enemy actions are hidden."
        override val difficultyChange: Float = 1f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.Fog,
            EncounterBehaviour.PostProcessing("fog_shader", false),
        )
    }

    data object MoneyForNothing : EncounterModifier() {
        override val displayName: String = "Money for Nothing"
        override val iconHandle: ResourceHandle = "encounter_modifier_money_for_nothing_icon"
        override val description: String = "If the Revolver didn't rotate last enemy and player turn: gain 2 reserve On-Turn-Begin"
        override val difficultyChange: Float = 0f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.MoneyForNothing(),
        )
    }

    data object Drunk : EncounterModifier() {
        override val displayName: String = "Drunk"
        override val iconHandle: ResourceHandle = "encounter_modifier_drunk_icon"
        override val description: String = "Cheers!!"
        override val difficultyChange: Float = 0.25f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.PostProcessing("drunk_shader", false),
            EncounterBehaviour.OverrideTheme(Themes.BATTLE_SALOON_FIGHT),
        )
    }

    data object SneakAttack : EncounterModifier() {
        override val displayName: String = "Sneak Attack"
        override val iconHandle: ResourceHandle = "encounter_modifier_sneak_attack_icon"
        override val description: String = "The enemies won't attack as long as you don't shoot a bullet at them."
        override val difficultyChange: Float = 0.25f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.SneakAttack()
        )
    }

    data object Unique : EncounterModifier() {
        override val displayName: String = "Unique"
        override val iconHandle: ResourceHandle = "encounter_modifier_unique_icon"
        override val description: String =
            "For every type of bullet where more than 1 is present in your deck, replace all but 1 with a normal Bullet"
        override val difficultyChange: Float = 0.35f

        override fun behaviours(): List<EncounterBehaviour> = listOf(EncounterBehaviour.Unique)
    }

    data object Draft : EncounterModifier() {
        override val displayName: String = "Draft"
        override val iconHandle: ResourceHandle = "encounter_modifier_draft_icon"
        override val description: String =
            "At the start of the Encounter draft your deck out of 14 choices of 3 cards"
        override val difficultyChange: Float = 1f

        override fun replaceScreen(): ScreenBuilder = DraftScreen.toBuilder()
    }

    data object Adventurous : EncounterModifier() {
        override val displayName: String = "Adventurous"
        override val iconHandle: ResourceHandle = "encounter_modifier_adventurous"
        override val description: String =
            "On-Turn-Begin: Create a random Bullet in your hand."
        override val difficultyChange: Float = -0.3f

        override fun behaviours(): List<EncounterBehaviour> = listOf(
            EncounterBehaviour.Adventurous
        )
    }

    abstract val displayName: String
    abstract val iconHandle: ResourceHandle
    abstract val description: String

    open val isRt: Boolean = false

    open fun behaviours(): List<EncounterBehaviour> = listOf()

    open fun replaceScreen(): ScreenBuilder? = null

    companion object {

        fun getFromName(name: String) = when (name.lowercase()) {
            "rain" -> Rain
            "frost" -> Frost
            "bewitchedmist" -> BewitchedMist
            "steelnerves" -> SteelNerves
            "moist" -> Moist
            "anofferyoucantrefuse" -> AnOfferYouCantRefuse
            "bulletskipping" -> BulletSkipping
            "sacrifice" -> Sacrifice
            "confused" -> Confused
            "fog" -> Fog
            "moneyfornothing" -> MoneyForNothing
            "drunk" -> Drunk
            "sneakattack" -> SneakAttack
            "unique" -> Unique
            "draft" -> Draft
            "adventurous" -> Adventurous
            else -> throw RuntimeException("Unknown Encounter Modifier: $name")
        }

        val blacklist: List<List<String>> by lazy {
            val config = ConfigFileManager.getConfigFile("runGeneratorConfig")
            config
                .get<OnjArray>("encounterModifierBlacklist")
                .value
                .map { pool ->
                    pool as OnjArray
                    pool.value.map { (it.value as String).lowercase() }
                }
        }

        fun isValid(modifiersList: List<String>): Boolean {
            val modifiers = modifiersList.map { it.lowercase() }
            modifiers.forEach { modifier ->
                blacklist.forEach { list ->
                    if (modifier !in list) return@forEach
                    list.forEach { toCheck ->
                        if (toCheck == modifier) return@forEach
                        if (toCheck in modifiers) return false
                    }
                }
            }
            return true
        }

        fun isBlacklisted(m1: String, m2: String): Boolean {
            blacklist.forEach { pool ->
                if (m1.lowercase() in pool && m2.lowercase() in pool) return true
            }
            return false
        }
    }
}
