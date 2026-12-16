package com.microwavestudios.fortyfive.encounterTests.enemyActions

import com.microwavestudios.fortyfive.game.card.CardType
import com.microwavestudios.fortyfive.game.enemy.EnemyAction
import com.microwavestudios.fortyfive.testing.AssertionValue
import com.microwavestudios.fortyfive.testing.GameControllerTest
import com.microwavestudios.fortyfive.utils.Timeline

class SniperActionsTest : GameControllerTest() {

    override val name: String = "enemyActions"

    override fun testTimeline(): Timeline = Timeline.timeline {
        waitForTurnBegin()
        test("targetMarked") {
            holster()
            waitForTurnBegin()
            later {
                val markedCards = cardHand
                    .allCards()
                    .count { it.isMarked }
                assert(AssertionValue.immediate(markedCards) equal 6)
            }
            dragCardOnSlot("bullet", 5)
            testLater("marked-card-changes-zones") {
                val card = cardInSlot(5)
                val aCard = AssertionValue.immediate(card)
                assert(aCard.aIsMarked() equal true)
                shootAtTargetedEnemy()
                assert(aCard.aIsMarked() equal false)
            }
        }
        test("targetEliminated") {
            holster()
            waitForTurnBegin()
            assert(aAmountHandCards() equal 4)
            later {
                controller.allCards.forEach { card ->
                    assert(AssertionValue.immediate(card).aIsMarked() equal false)
                }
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
        CardType.fromString("bullet"),
    )

    override fun scriptedEnemies(): List<Pair<Int, List<Pair<Int, EnemyAction?>>>> = listOf(
        40 to listOf(
            0 to EnemyAction.TargetMarked(6, null),
            1 to EnemyAction.TargetEliminated(null)
        ),
    )
}
