package com.crownloop.sim

import com.crownloop.engine.Game
import com.crownloop.engine.GreedyAi
import com.crownloop.engine.Phase

/**
 * Plays many AI-vs-AI games and prints balance numbers.
 * Usage: simulator [games] [players]   (defaults: 1000 games, 2 players)
 */
fun main(args: Array<String>) {
    val games = args.getOrNull(0)?.toInt() ?: 1000
    val playerCount = args.getOrNull(1)?.toInt() ?: 2
    val ai = GreedyAi()

    val rounds = mutableListOf<Int>()
    val winsBySeat = IntArray(playerCount)
    var byRenown = 0
    var byMarketOrCap = 0
    val boughtByWinners = mutableMapOf<String, Int>()

    repeat(games) { seed ->
        val game = Game(List(playerCount) { "AI ${it + 1}" }, seed = seed.toLong())
        while (game.phase != Phase.GAME_OVER) ai.playTurn(game)
        val w = game.winner!!
        winsBySeat[w.id]++
        rounds += game.turnNumber
        if (game.renown(w) >= game.rules.renownToWin) byRenown++ else byMarketOrCap++
        w.allCards.filter { it.def.marketCopies > 0 }.forEach {
            boughtByWinners.merge(it.def.name, 1, Int::plus)
        }
    }

    val sorted = rounds.sorted()
    println("Games: $games, players: $playerCount")
    println("Rounds per game: avg %.1f, median %d, min %d, max %d".format(
        rounds.average(), sorted[sorted.size / 2], sorted.first(), sorted.last()))
    println("Won by reaching Renown target: $byRenown, by other ending: $byMarketOrCap")
    println("Wins by seat: ${winsBySeat.withIndex().joinToString { (i, n) -> "seat ${i + 1}: $n" }}")
    println("Cards in winners' decks (total copies):")
    boughtByWinners.entries.sortedByDescending { it.value }.forEach { (name, n) -> println("  %-20s %d".format(name, n)) }
}
