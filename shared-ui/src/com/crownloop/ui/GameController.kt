package com.crownloop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crownloop.engine.Card
import com.crownloop.engine.CardType
import com.crownloop.engine.Game
import com.crownloop.engine.GreedyAi
import com.crownloop.engine.IllegalMoveException
import com.crownloop.engine.Phase
import com.crownloop.engine.TargetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val HUMAN_ID = 0
private val RIVAL_NAMES = listOf("Baron Bramble", "Duchess Fizz", "Old King Pudding")

/**
 * Holds the running game for the UI, shared by the Android and desktop apps. The engine is mutable,
 * so every change bumps [version]; composables read [version] to know they must redraw.
 * [scope] runs the computer rivals' turns and should outlive screen rotations (Android: viewModelScope).
 */
class GameController(private val scope: CoroutineScope) {
    var game by mutableStateOf<Game?>(null)
        private set
    var version by mutableIntStateOf(0)
        private set

    /** A card the player tapped that still needs a target (a Holding, a creature or another card). */
    var selected by mutableStateOf<Card?>(null)
        private set

    /** Holding index the player is looking at in the details sheet. */
    var inspected by mutableStateOf<Int?>(null)
    var showMarket by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var aiThinking by mutableStateOf(false)
        private set

    private val ai = GreedyAi()

    fun newGame(rivals: Int) {
        game = Game(listOf("You") + RIVAL_NAMES.take(rivals))
        selected = null
        inspected = null
        message = null
        bump()
    }

    fun quit() {
        game = null
    }

    fun act(block: Game.() -> Unit) {
        val g = game ?: return
        if (g.current.id != HUMAN_ID) return
        try {
            g.block()
            message = null
        } catch (e: IllegalMoveException) {
            message = e.message
        }
        bump()
    }

    fun endTurn() {
        selected = null
        act { endTurn() }
        runAiTurns()
    }

    /** Challenge with every creature and piece of equipment in hand. */
    fun challengeWithEverything() {
        act {
            val hand = current.hand
            challenge(
                hand.filter { it.def.type == CardType.CREATURE }.map { it.uid },
                hand.filter { it.def.type == CardType.EQUIPMENT }.map { it.uid },
            )
        }
    }

    fun onCardTapped(card: Card) {
        val sel = selected
        when {
            sel != null && sel.def.target == TargetKind.CARD_IN_HAND && sel != card -> {
                selected = null
                act { playCard(sel.uid, card.uid) }
            }
            sel == card -> selected = null
            card.def.target == TargetKind.NONE -> act { playCard(card.uid) }
            else -> {
                selected = card
                message = when (card.def.target) {
                    TargetKind.OWN_HOLDING -> "Tap one of your Holdings to guard it"
                    TargetKind.OWN_GARRISON_UNIT -> "Tap one of your guarded Holdings to equip a creature"
                    TargetKind.RIVAL_HOLDING -> "Tap a rival's Holding"
                    TargetKind.CARD_IN_HAND -> "Tap another card in your hand to remove it"
                    TargetKind.NONE -> null
                }
            }
        }
    }

    fun onSpaceTapped(index: Int) {
        val g = game ?: return
        val sel = selected
        if (sel == null) {
            if (g.holdings.containsKey(index)) inspected = index
            return
        }
        selected = null
        val target = when (sel.def.target) {
            TargetKind.OWN_GARRISON_UNIT ->
                g.holdings[index]?.garrison?.minByOrNull { it.equipment.size }?.creature?.uid
            else -> index
        }
        act { playCard(sel.uid, target) }
    }

    private fun runAiTurns() {
        val g = game ?: return
        if (g.phase == Phase.GAME_OVER || g.current.id == HUMAN_ID) return
        aiThinking = true
        scope.launch {
            while (g.phase != Phase.GAME_OVER && g.current.id != HUMAN_ID) {
                delay(900)
                ai.playTurn(g)
                bump()
            }
            aiThinking = false
        }
    }

    private fun bump() {
        version++
    }
}
