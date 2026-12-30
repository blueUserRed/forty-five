package com.microwavestudios.fortyfive.game.enemy

import com.microwavestudios.fortyfive.game.controller.GameController
import com.microwavestudios.fortyfive.onjNamespaces.OnjEnemyPredicate
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.utils.*
import onj.value.OnjArray
import onj.value.OnjNamedObject
import onj.value.OnjObject

class EnemyBrain(
    private val enemyActions: List<EnemyActionOption>
) {

    fun selectAction(enemy: Enemy, controller: GameController, difficulty: Double): NextEnemyAction {
        if (enemyActions.isEmpty()) return NextEnemyAction.None
        val winner = enemyActions
            .filter { it.maxExecutions == -1 || it.executions < it.maxExecutions }
            .filter { option -> option.selectionConditions.all { it(enemy, controller) } }
            .zipToFirst { it.weight(enemy, controller) }
            .weightedRandomOrNull(controller.random)
            ?: return NextEnemyAction.None
        if (winner.action == null) return NextEnemyAction.None
        winner.executions++
        val variant = winner
            .variants
            .zipToFirst { it.weight(enemy, controller) }
            .weightedRandom(controller.random)
        val data = EnemyAction.EnemyActionData(
            false,
            difficulty,
            enemy,
            controller,
            winner.overrideTitle,
            winner.overrideDescription,
            winner.overrideIcon,
            winner.overrideSecondaryIcon
        )
        return when (variant) {
            is EnemyActionVariant.Normal -> {
                val action = winner.action.copy(data)
                NextEnemyAction.ShownEnemyAction(action)
            }
            is EnemyActionVariant.Hidden -> {
                val data = data.copy(isHidden = true)
                val action = winner.action.copy(data)
                NextEnemyAction.HiddenEnemyAction(action)
            }
            is EnemyActionVariant.DamageHybrid -> {
                val hybridAction = winner.action.copy(data)
                val action = EnemyAction.DamageHybrid(variant.min, variant.max, variant.piercing, hybridAction, data)
                NextEnemyAction.ShownEnemyAction(action)
            }
            is EnemyActionVariant.DamageCombo -> {
                val comboAction = winner.action.copy(data)
                val action = EnemyAction.DamageCombo(variant.min, variant.max, variant.piercing, comboAction, data)
                NextEnemyAction.ShownEnemyAction(action)
            }
        }
    }

    data class EnemyActionOption(
        val action: EnemyAction?,
        val weight: EnemyActionValue,
        val maxExecutions: Int,
        val selectionConditions: List<EnemyPredicate>,
        val variants: List<EnemyActionVariant>,
        var executions: Int,
        val overrideTitle: String?,
        val overrideDescription: String?,
        val overrideIcon: ResourceHandle?,
        val overrideSecondaryIcon: ResourceHandle?
    )



    sealed class EnemyActionVariant(val weight: EnemyActionValue) {

        class Normal(weight: EnemyActionValue) : EnemyActionVariant(weight)
        class Hidden(weight: EnemyActionValue) : EnemyActionVariant(weight)
        class DamageHybrid(
            weight: EnemyActionValue,
            val min: Int, val max: Int,
            val piercing: Boolean
        ) : EnemyActionVariant(weight)
        class DamageCombo(
            weight: EnemyActionValue,
            val min: Int, val max: Int,
            val piercing: Boolean
        ) : EnemyActionVariant(weight)

        companion object {

            fun fromOnj(obj: OnjNamedObject): EnemyActionVariant = when (obj.name) {
                "Normal" -> Normal(obj.get<EnemyActionValue>("weight"))
                "Hidden" -> Hidden(obj.get<EnemyActionValue>("weight"))
                "DmgHybrid" -> DamageHybrid(
                    obj.get<EnemyActionValue>("weight"),
                    obj.get<Long>("min").toInt(),
                    obj.get<Long>("max").toInt(),
                    obj.get<Boolean>("isPiercing")
                )
                "DmgCombo" -> DamageCombo(
                    obj.get<EnemyActionValue>("weight"),
                    obj.get<Long>("min").toInt(),
                    obj.get<Long>("max").toInt(),
                    obj.get<Boolean>("isPiercing")
                )
                else -> illegalState("Unknown EnemyActionVariant '${obj.name}'")
            }
        }
    }

    companion object {

        fun fromOnj(onj: OnjObject): EnemyBrain = onj
            .get<OnjArray>("actions")
            .value
            .map { obj ->
                obj as OnjObject
                val weight = obj.get<EnemyActionValue>("weight")
                val action = obj.get<EnemyAction?>("action")
                val maxExecutions = obj.getOr("maxExecutions", -1L).toInt()

                val selectionConditions = obj.getOr<OnjArray?>("selectionConditions", null)
                    ?.value
                    ?.map { (it as OnjEnemyPredicate).value }
                    ?: listOf()

                val variants = obj.getOr<OnjArray?>("variants", null)?.value?.map {
                    it as OnjNamedObject
                    EnemyActionVariant.fromOnj(it)
                } ?: listOf(EnemyActionVariant.Normal({ _, _ -> 1 }))

                EnemyActionOption(
                    action,
                    weight,
                    maxExecutions,
                    selectionConditions,
                    variants,
                    0,
                    obj.getOr<String?>("overrideTitle", null),
                    obj.getOr<String?>("overrideDescription", null),
                    obj.getOr<String?>("overrideIcon", null),
                    obj.getOr<String?>("overrideSecondaryIcon", null),
                )
            }.let { EnemyBrain(it) }

    }
}
