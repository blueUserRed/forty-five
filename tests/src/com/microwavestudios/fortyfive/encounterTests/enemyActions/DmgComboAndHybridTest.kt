package com.microwavestudios.fortyfive.encounterTests.enemyActions

import com.microwavestudios.fortyfive.game.card.CardType
import com.microwavestudios.fortyfive.game.enemy.EnemyAction
import com.microwavestudios.fortyfive.testing.GameControllerTest
import com.microwavestudios.fortyfive.utils.Timeline

class DmgComboAndHybridTest : GameControllerTest() {

    override val name: String = "enemyActions"

    override fun testTimeline(): Timeline = Timeline.timeline {
        var healthCrossCheck = 100
        waitForTurnBegin()
        dragCardOnSlot("bullet", 5)
        test("damageCombo") {
            test("parry") {
                holster()
                handleNextParry(true)
                waitForTurnBegin()
                assert(aCardInHand("silverBullet").isNull())
            }
            test("no-parry") {
                holster()
                waitForTurnBegin()
                healthCrossCheck -= 5
                assert(aCurrentPlayerHealth() equal healthCrossCheck)
                assert(aCardInHand("leadersBullet").isNotNull())
            }
        }
        dragCardOnSlot("bullet", 5)
        test("damageHybrid") {
            test("parry") {
                holster()
                handleNextParry(true)
                waitForTurnBegin()
                assert(aCardInHand("incendiaryBullet").isNotNull())
            }
            test("no-parry") {
                holster()
                waitForTurnBegin()
                healthCrossCheck -= 5
                assert(aCurrentPlayerHealth() equal healthCrossCheck)
                assert(aCardInHand("rottenBullet").isNotNull())
            }
        }
    }

    override fun seed(): Long = 123456789

    override fun deck(): List<CardType> = listOf(
        CardType.fromString("bullet"),
        CardType.fromString("bullet"),
        CardType.fromString("bullet"),
        CardType.fromString("bullet"),
        CardType.fromString("bullet"),
    )

    override fun scriptedEnemies(): List<Pair<Int, List<Pair<Int, EnemyAction?>>>> = listOf(
        40 to listOf(
            0 to EnemyAction.DamageCombo(
                5, 5,
                false,
                EnemyAction.GivePlayerCard(
                    CardType.fromString("silverBullet"), null
                ),
                null
            ),
            1 to EnemyAction.DamageCombo(
                5, 5,
                false,
                EnemyAction.GivePlayerCard(
                    CardType.fromString("leadersBullet"), null
                ),
                null
            ),
            2 to EnemyAction.DamageHybrid(
                5, 5,
                false,
                EnemyAction.GivePlayerCard(
                    CardType.fromString("incendiaryBullet"), null
                ),
                null
            ),
            3 to EnemyAction.DamageHybrid(
                5, 5,
                false,
                EnemyAction.GivePlayerCard(
                    CardType.fromString("rottenBullet"), null
                ),
                null
            ),
        ),
    )
}
