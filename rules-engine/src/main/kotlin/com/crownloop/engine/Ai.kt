package com.crownloop.engine

/**
 * A simple rule-based opponent. It plays a whole turn for the current player using only legal actions.
 * [landBias] above 1 favors buying land and upgrades over cards; below 1 favors building the deck.
 */
class GreedyAi(private val landBias: Double = 1.0) {

    fun playTurn(game: Game) {
        val p = game.current
        check(game.phase == Phase.BEFORE_ROLL)
        playEconomy(game, p)
        game.roll()
        if (game.phase == Phase.SPACE_DECISION) decide(game, p)
        if (game.phase == Phase.GAME_OVER) return
        mainPhase(game, p)
        if (game.phase == Phase.MAIN) game.endTurn()
    }

    private fun decide(game: Game, p: Player) {
        when (val d = game.decision) {
            is Decision.Purchase -> if (p.gold >= d.price) game.buyHolding() else game.declineHolding()
            is Decision.Toll -> {
                val hymns = p.hand.filter { c -> c.def.effects.any { it is Effect.ChallengePower } }
                val creatures = p.hand.filter { it.def.type == CardType.CREATURE }
                val gear = p.hand.filter { it.def.type == CardType.EQUIPMENT }
                val power = creatures.sumOf { it.def.power } + gear.sumOf { it.def.power } +
                    hymns.sumOf { c -> c.def.effects.filterIsInstance<Effect.ChallengePower>().sumOf { it.amount } } +
                    p.challengePower
                val worthIt = d.toll >= 2 || game.holding(d.holding).tier == 0
                if (creatures.isNotEmpty() && power > d.defense && worthIt) {
                    hymns.forEach { game.playCard(it.uid) }
                    game.challenge(creatures.map { it.uid }, gear.map { it.uid })
                } else {
                    game.payToll()
                }
            }
            null -> Unit
        }
    }

    private fun mainPhase(game: Game, p: Player) {
        playEconomy(game, p)
        playSpells(game, p)
        garrison(game, p)
        if (game.phase == Phase.GAME_OVER) return
        invest(game, p)
    }

    /** Plays every card that only produces gold or cards. */
    private fun playEconomy(game: Game, p: Player) {
        while (true) {
            val card = p.hand.firstOrNull { c ->
                c.def.type == CardType.SUPPORT && c.def.target == TargetKind.NONE
            } ?: break
            game.playCard(card.uid)
        }
        // Purge a Coin Pouch once the deck has better economy.
        val purge = p.hand.firstOrNull { it.def == CardLibrary.PURGE }
        val pouch = p.hand.firstOrNull { it.def == CardLibrary.COIN_POUCH }
        if (purge != null && pouch != null && p.allCards.count { it.def == CardLibrary.COIN_POUCH } > 3) {
            game.playCard(purge.uid, pouch.uid)
        }
    }

    private fun playSpells(game: Game, p: Player) {
        val rivals = game.holdings.values.filter { it.ownerId != null && it.ownerId != p.id }
        for (card in p.hand.filter { it.def.type == CardType.SPELL }) {
            val e = card.def.effects
            when {
                e.any { it is Effect.DoubleNextToll } && !p.doubleNextToll && game.holdingsOf(p).isNotEmpty() ->
                    game.playCard(card.uid)
                e.any { it == Effect.LowerTier } -> rivals.filter { it.tier > 0 }
                    .maxByOrNull { game.toll(it) }?.let { game.playCard(card.uid, it.space.index) }
                e.any { it is Effect.DamageGarrison } -> rivals.filter { it.garrison.isNotEmpty() }
                    .maxByOrNull { it.tier }?.let { game.playCard(card.uid, it.space.index) }
            }
        }
    }

    /** Sends creatures to guard the most valuable Holdings and gives them equipment. */
    private fun garrison(game: Game, p: Player) {
        val creatures = p.hand.filter { it.def.type == CardType.CREATURE }.sortedByDescending { it.def.health }
        for (c in creatures) {
            val target = game.holdingsOf(p).filter { game.freeSlots(it) > 0 }
                .maxWithOrNull(compareBy({ it.tier }, { it.space.price })) ?: break
            game.playCard(c.uid, target.space.index)
        }
        for (gear in p.hand.filter { it.def.type == CardType.EQUIPMENT }) {
            val unit = game.holdingsOf(p).sortedByDescending { it.tier }
                .flatMap { it.garrison }.minByOrNull { it.equipment.size } ?: break
            game.playCard(gear.uid, unit.creature.uid)
        }
    }

    private fun invest(game: Game, p: Player) {
        // Upgrade the Holding with the best toll increase per gold spent.
        val upgradable = game.holdingsOf(p).mapNotNull { h -> game.upgradeCost(p, h)?.let { h to it } }
            .filter { (_, cost) -> cost <= p.gold }
        val best = upgradable.maxByOrNull { (h, cost) ->
            val gain = h.space.baseToll * (game.rules.tollMultipliers[h.tier + 1] - game.rules.tollMultipliers[h.tier])
            (gain + 1.0) / (cost + 1.0)
        }
        // Save gold for land when few Holdings are owned, unless the deck is still starter-heavy.
        val reserve = if (game.holdingsOf(p).size < 4) (4 * landBias).toInt() else 0
        if (best != null && landBias >= 0.5) game.upgrade(best.first.space.index)

        while (game.phase == Phase.MAIN) {
            val affordable = game.market.withIndex()
                .filter { (_, c) -> game.marketPrice(p, c) <= p.gold - reserve && c.def.cost >= 2 }
            val pick = affordable.maxByOrNull { (_, c) -> value(c.def) } ?: break
            game.buyCard(pick.index)
        }
    }

    private fun value(def: CardDef): Double = when (def.type) {
        CardType.SUPPORT -> def.cost * 1.2
        CardType.CREATURE -> def.cost * 1.0
        CardType.EQUIPMENT -> def.cost * 0.8
        CardType.SPELL -> def.cost * 0.9
    }
}
