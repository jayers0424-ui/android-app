package com.crownloop.engine

import kotlin.random.Random

enum class Phase {
    /** Play support or movement cards, then roll. */
    BEFORE_ROLL,

    /** Landed on a Holding that needs a choice: buy it, or pay or challenge. */
    SPACE_DECISION,

    /** Play cards, buy from the Market, upgrade, then end the turn. */
    MAIN,
    GAME_OVER,
}

class GarrisonUnit(val creature: Card, val equipment: MutableList<Card> = mutableListOf()) {
    val power get() = creature.def.power + equipment.sumOf { it.def.power }
    val baseHealth get() = creature.def.health + equipment.sumOf { it.def.health }
    val cards get() = listOf(creature) + equipment
}

class HoldingState(val space: Space.Holding) {
    var ownerId: Int? = null
    var tier: Int = 0
    val garrison: MutableList<GarrisonUnit> = mutableListOf()
}

class Player(val id: Int, val name: String) {
    var position = 0
    var gold = 0
    val deck = ArrayDeque<Card>() // top of deck is the front
    val hand = mutableListOf<Card>()
    val discard = mutableListOf<Card>()
    val inPlay = mutableListOf<Card>()
    var trashed = 0

    // Per-turn modifiers
    var extraMove = 0
    var upgradeDiscount = 0
    var marketDiscount = 0
    var challengePower = 0
    var upgradedThisTurn = false

    // Lasting modifiers
    var doubleNextToll = false
    var safeUntilNextTurn = false

    val allCards get() = deck + hand + discard + inPlay
}

sealed interface Decision {
    /** Landed on an unowned Holding you can buy. */
    data class Purchase(val holding: Int, val price: Int) : Decision

    /** Landed on a rival's Holding: pay [toll] or challenge. */
    data class Toll(val holding: Int, val toll: Int, val defense: Int) : Decision
}

data class ChallengeResult(val attackPower: Int, val defense: Int, val attackerWon: Boolean, val captured: Boolean)

class IllegalMoveException(message: String) : IllegalStateException(message)

/**
 * One game of Crownloop. Holds all state and enforces the rules. The UI and AI call the action methods
 * (roll, buyHolding, challenge, playCard, buyCard, upgrade, endTurn); each throws [IllegalMoveException]
 * if the move is not allowed right now, and leaves the state untouched in that case.
 */
class Game(
    playerNames: List<String>,
    seed: Long = Random.nextLong(),
    val rules: Rules = Rules(),
    val board: Board = Board.standard(),
) {
    private val rng = Random(seed)
    private var nextUid = 0

    val players: List<Player> = playerNames.mapIndexed { i, n -> Player(i, n) }
    val holdings: Map<Int, HoldingState> = board.holdings.associate { it.index to HoldingState(it) }
    val marketPile = ArrayDeque<Card>()
    val market = mutableListOf<Card>()
    val log = mutableListOf<String>()

    var currentIndex = 0
        private set
    var phase = Phase.BEFORE_ROLL
        private set
    var turnNumber = 1
        private set
    var decision: Decision? = null
        private set
    var lastRoll = 0
        private set
    var winner: Player? = null
        private set

    val current get() = players[currentIndex]

    init {
        require(playerNames.size in 2..4) { "Crownloop needs 2 to 4 players" }
        val pile = CardLibrary.all.flatMap { def -> List(def.marketCopies) { newCard(def) } }.shuffled(rng)
        marketPile.addAll(pile)
        refillMarket()
        for (p in players) {
            p.gold = rules.startingGold + p.id * rules.seatGoldBonus
            val starter = List(7) { newCard(CardLibrary.COIN_POUCH) } + List(3) { newCard(CardLibrary.VILLAGE_MILITIA) }
            p.deck.addAll(starter.shuffled(rng))
            draw(p, rules.handSize)
        }
        startTurn()
    }

    // ---------------------------------------------------------------- queries

    fun holding(index: Int) = holdings[index] ?: throw IllegalMoveException("Space $index is not a Holding")
    fun holdingsOf(player: Player) = holdings.values.filter { it.ownerId == player.id }

    fun ownsRegion(player: Player, region: Region) =
        board.holdingsIn(region).all { holdings.getValue(it.index).ownerId == player.id }

    fun renown(player: Player): Int {
        val owned = holdingsOf(player)
        val fromHoldings = owned.sumOf { rules.tierRenown[it.tier] }
        val fromRegions = Region.entries.count { ownsRegion(player, it) } * rules.regionRenown
        return fromHoldings + fromRegions
    }

    fun toll(h: HoldingState): Int = h.space.baseToll * rules.tollMultipliers[h.tier]

    fun unitHealth(h: HoldingState, unit: GarrisonUnit): Int {
        val owner = h.ownerId?.let { players[it] } ?: return unit.baseHealth
        return unit.baseHealth + if (ownsRegion(owner, Region.THORNWOOD)) 1 else 0
    }

    /** What an attacker must beat: garrison Health plus the Holding's tier Defense. */
    fun defense(h: HoldingState): Int {
        val owner = h.ownerId?.let { players[it] }
        val regionBonus = if (owner != null && ownsRegion(owner, Region.MISTVALE)) 1 else 0
        return h.garrison.sumOf { unitHealth(h, it) } + rules.tierDefense[h.tier] + regionBonus
    }

    fun upgradeCost(player: Player, h: HoldingState): Int? {
        if (h.tier >= rules.maxTier) return null
        val skycrown = if (ownsRegion(player, Region.SKYCROWN)) 1 else 0
        return (rules.upgradeCosts[h.tier] - player.upgradeDiscount - skycrown).coerceAtLeast(0)
    }

    fun marketPrice(player: Player, card: Card) = (card.def.cost - player.marketDiscount).coerceAtLeast(0)

    fun freeSlots(h: HoldingState) = rules.garrisonSlots[h.tier] - h.garrison.size

    // ---------------------------------------------------------------- actions

    /** Roll the die, move, and resolve the space you land on. */
    fun roll(): Int {
        expectPhase(Phase.BEFORE_ROLL)
        val p = current
        val die = rng.nextInt(1, 7)
        lastRoll = die
        val steps = die + p.extraMove
        p.extraMove = 0
        say("${p.name} rolls $die and moves $steps")
        for (step in 1..steps) {
            p.position = (p.position + 1) % board.size
            val space = board.spaces[p.position]
            if (space is Space.Corner && space.kind == CornerKind.WAYSTONE) {
                p.gold += rules.passWaystoneGold
                say("${p.name} passes the Waystone: +${rules.passWaystoneGold} gold")
            }
            if (space is Space.Holding) payMarshToll(p, space)
        }
        resolveLanding(p)
        return die
    }

    fun buyHolding() {
        val d = decision as? Decision.Purchase ?: throw IllegalMoveException("Nothing to buy here")
        val p = current
        if (p.gold < d.price) throw IllegalMoveException("Not enough gold")
        p.gold -= d.price
        holding(d.holding).ownerId = p.id
        say("${p.name} claims ${holding(d.holding).space.name} for ${d.price} gold")
        toMain()
        checkWin()
    }

    fun declineHolding() {
        if (decision !is Decision.Purchase) throw IllegalMoveException("Nothing to decline")
        toMain()
    }

    fun payToll() {
        val d = decision as? Decision.Toll ?: throw IllegalMoveException("No toll is due")
        val h = holding(d.holding)
        pay(current, players[h.ownerId!!], d.toll)
        toMain()
    }

    /**
     * Challenge the rival Holding you landed on with creatures (and optionally equipment) from your hand.
     * Equipment adds to the total Power. If you win and the Holding was an undefended Camp, you may
     * [capture] it by paying its price.
     */
    fun challenge(creatureUids: List<Int>, equipmentUids: List<Int> = emptyList(), capture: Boolean = true): ChallengeResult {
        val d = decision as? Decision.Toll ?: throw IllegalMoveException("Nothing to challenge here")
        val p = current
        val creatures = creatureUids.map { uid -> handCard(p, uid) }
        val equipment = equipmentUids.map { uid -> handCard(p, uid) }
        if (creatures.isEmpty()) throw IllegalMoveException("A challenge needs at least one creature")
        if (creatures.any { it.def.type != CardType.CREATURE }) throw IllegalMoveException("Only creatures can lead a challenge")
        if (equipment.any { it.def.type != CardType.EQUIPMENT }) throw IllegalMoveException("Only equipment can be added")

        val h = holding(d.holding)
        val owner = players[h.ownerId!!]
        val power = creatures.sumOf { it.def.power } + equipment.sumOf { it.def.power } + p.challengePower
        val defense = defense(h)
        (creatures + equipment).forEach { p.hand.remove(it); p.inPlay.add(it) }

        // Attack damage is spread over the garrison in order; defeated creatures return to their owner's discard pile.
        var damage = power
        val iter = h.garrison.iterator()
        while (iter.hasNext() && damage > 0) {
            val unit = iter.next()
            val hp = unitHealth(h, unit)
            if (damage >= hp) {
                damage -= hp
                iter.remove()
                owner.discard.addAll(unit.cards)
                say("${unit.creature.def.name} guarding ${h.space.name} is defeated")
            } else {
                damage = 0
            }
        }

        val won = power > defense
        var captured = false
        if (won) {
            say("${p.name} wins the challenge at ${h.space.name} ($power vs $defense)")
            if (h.tier > 0) {
                h.tier--
            } else if (h.garrison.isEmpty() && capture && p.gold >= h.space.price) {
                p.gold -= h.space.price
                h.ownerId = p.id
                captured = true
                say("${p.name} captures ${h.space.name}")
            }
        } else {
            say("${p.name} loses the challenge at ${h.space.name} ($power vs $defense)")
            pay(p, owner, d.toll + 1)
        }
        toMain()
        checkWin()
        return ChallengeResult(power, defense, won, captured)
    }

    /**
     * Play a card from hand. [target] depends on the card's [TargetKind]: a Holding index for
     * OWN_HOLDING / RIVAL_HOLDING, a creature uid for OWN_GARRISON_UNIT, a card uid for CARD_IN_HAND.
     */
    fun playCard(uid: Int, target: Int? = null) {
        if (phase == Phase.GAME_OVER) throw IllegalMoveException("The game is over")
        val p = current
        val card = handCard(p, uid)
        val def = card.def
        if (def.effects.any { it is Effect.ExtraMove } && phase != Phase.BEFORE_ROLL) {
            throw IllegalMoveException("${def.name} must be played before you roll")
        }
        when (def.type) {
            CardType.CREATURE -> {
                val h = ownHolding(p, target)
                if (freeSlots(h) <= 0) throw IllegalMoveException("${h.space.name} has no free garrison slot")
                p.hand.remove(card)
                h.garrison.add(GarrisonUnit(card))
                say("${p.name} garrisons ${def.name} at ${h.space.name}")
                return
            }
            CardType.EQUIPMENT -> {
                val (h, unit) = ownUnit(p, target)
                p.hand.remove(card)
                unit.equipment.add(card)
                say("${p.name} equips ${def.name} to ${unit.creature.def.name} at ${h.space.name}")
                return
            }
            else -> Unit
        }
        // Validate the target before changing anything.
        val rival = if (def.target == TargetKind.RIVAL_HOLDING) rivalHolding(p, target) else null
        val trashTarget = if (def.target == TargetKind.CARD_IN_HAND) {
            val t = target?.let { t -> p.hand.firstOrNull { it.uid == t && it.uid != uid } }
            t ?: throw IllegalMoveException("Choose another card in your hand")
        } else null

        p.hand.remove(card)
        p.inPlay.add(card)
        say("${p.name} plays ${def.name}")
        if (def.type == CardType.SPELL && ownsRegion(p, Region.EMBERPEAKS)) p.gold += 1
        for (e in def.effects) {
            when (e) {
                is Effect.GainGold -> p.gold += e.amount
                is Effect.Draw -> draw(p, e.count)
                is Effect.GoldPerHolding -> p.gold += minOf(e.max, holdingsOf(p).size)
                is Effect.UpgradeDiscount -> p.upgradeDiscount += e.amount
                is Effect.ExtraMove -> p.extraMove += e.amount
                is Effect.DoubleNextToll -> p.doubleNextToll = true
                is Effect.ChallengePower -> p.challengePower += e.amount
                is Effect.LowerTier -> if (rival!!.tier > 0) rival.tier--
                is Effect.DamageGarrison -> damageGarrison(rival!!, e.amount)
                is Effect.TrashCard -> {
                    p.hand.remove(trashTarget!!)
                    p.trashed++
                    say("${p.name} removes ${trashTarget.def.name} from their deck")
                }
            }
        }
    }

    fun buyCard(marketIndex: Int) {
        expectPhase(Phase.MAIN)
        val p = current
        val card = market.getOrNull(marketIndex) ?: throw IllegalMoveException("No card in that Market slot")
        val price = marketPrice(p, card)
        if (p.gold < price) throw IllegalMoveException("Not enough gold")
        p.gold -= price
        p.marketDiscount = 0
        market.removeAt(marketIndex)
        p.discard.add(card)
        refillMarket()
        say("${p.name} buys ${card.def.name} for $price gold")
    }

    /** Raise one of your Holdings by a tier. One upgrade per turn. */
    fun upgrade(holdingIndex: Int) {
        expectPhase(Phase.MAIN)
        val p = current
        if (p.upgradedThisTurn) throw IllegalMoveException("You already upgraded this turn")
        val h = ownHolding(p, holdingIndex)
        val cost = upgradeCost(p, h) ?: throw IllegalMoveException("${h.space.name} is already a Citadel")
        if (p.gold < cost) throw IllegalMoveException("Not enough gold")
        p.gold -= cost
        p.upgradeDiscount = 0
        p.upgradedThisTurn = true
        h.tier++
        say("${p.name} upgrades ${h.space.name} to tier ${h.tier} for $cost gold")
        checkWin()
    }

    fun endTurn() {
        expectPhase(Phase.MAIN)
        val p = current
        p.discard.addAll(p.inPlay)
        p.discard.addAll(p.hand)
        p.inPlay.clear()
        p.hand.clear()
        draw(p, rules.handSize)
        p.extraMove = 0
        p.upgradeDiscount = 0
        p.marketDiscount = 0
        p.challengePower = 0
        p.upgradedThisTurn = false

        if (market.isEmpty() || turnNumber >= rules.maxTurns) {
            finishByRenown()
            return
        }
        currentIndex = (currentIndex + 1) % players.size
        if (currentIndex == 0) turnNumber++
        startTurn()
    }

    // ---------------------------------------------------------------- internals

    private fun startTurn() {
        val p = current
        p.safeUntilNextTurn = false
        val income = holdingsOf(p).count { it.tier >= 2 } + if (ownsRegion(p, Region.GOLDENREACH)) 1 else 0
        if (income > 0) {
            p.gold += income
            say("${p.name} collects $income gold income")
        }
        phase = Phase.BEFORE_ROLL
        decision = null
    }

    // internal so tests can place a player on a space directly.
    internal fun resolveLanding(p: Player) {
        when (val space = board.spaces[p.position]) {
            is Space.Corner -> {
                when (space.kind) {
                    CornerKind.WAYSTONE -> Unit // already paid when passing
                    CornerKind.BAZAAR -> p.marketDiscount = rules.bazaarDiscount
                    CornerKind.RIFT -> riftReward(p)
                    CornerKind.SANCTUARY -> {
                        p.safeUntilNextTurn = true
                        val creature = p.discard.firstOrNull { it.def.type == CardType.CREATURE }
                        if (creature != null) {
                            p.discard.remove(creature)
                            p.hand.add(creature)
                        }
                    }
                }
                say("${p.name} lands on the ${space.name}")
                toMain()
            }
            is Space.Omen -> {
                omen(p)
                toMain()
            }
            is Space.Holding -> {
                val h = holdings.getValue(space.index)
                when (val owner = h.ownerId) {
                    null -> if (p.gold >= space.price) {
                        phase = Phase.SPACE_DECISION
                        decision = Decision.Purchase(space.index, space.price)
                    } else toMain()
                    p.id -> toMain()
                    else -> if (players[owner].safeUntilNextTurn) toMain() else {
                        phase = Phase.SPACE_DECISION
                        decision = Decision.Toll(space.index, toll(h), defense(h))
                    }
                }
            }
        }
    }

    private fun riftReward(p: Player) {
        val spell = market.filter { it.def.type == CardType.SPELL }.minByOrNull { it.def.cost }
        if (spell != null) {
            market.remove(spell)
            p.hand.add(spell)
            refillMarket()
            say("${p.name} draws ${spell.def.name} from the Rift")
        } else {
            p.gold += 2
        }
    }

    private fun omen(p: Player) {
        when (rng.nextInt(4)) {
            0 -> {
                players.forEach { it.gold += holdingsOf(it).size }
                say("Omen: Harvest. Everyone gains 1 gold per Holding")
            }
            1 -> {
                players.forEach { pl ->
                    val h = holdingsOf(pl).firstOrNull { it.garrison.isNotEmpty() } ?: return@forEach
                    val unit = h.garrison.removeAt(0)
                    pl.discard.addAll(unit.cards)
                }
                say("Omen: Storm. Each ruler loses one garrisoned creature")
            }
            2 -> {
                p.gold += 3
                say("Omen: Windfall. ${p.name} gains 3 gold")
            }
            else -> {
                draw(p, 2)
                say("Omen: Fair Winds. ${p.name} draws 2 cards")
            }
        }
    }

    private fun payMarshToll(mover: Player, space: Space.Holding) {
        if (space.region != Region.SALTMARSH) return
        val owner = holdings.getValue(space.index).ownerId?.let { players[it] } ?: return
        if (owner.id != mover.id && ownsRegion(owner, Region.SALTMARSH) && mover.gold > 0) {
            mover.gold--
            owner.gold++
        }
    }

    private fun damageGarrison(h: HoldingState, amount: Int) {
        val owner = players[h.ownerId!!]
        var dmg = amount
        val iter = h.garrison.iterator()
        while (iter.hasNext() && dmg > 0) {
            val unit = iter.next()
            val hp = unitHealth(h, unit)
            if (dmg >= hp) {
                dmg -= hp
                iter.remove()
                owner.discard.addAll(unit.cards)
            } else dmg = 0
        }
    }

    /** Pays a toll, selling off Holding tiers (then Holdings) at half value if the payer is short. */
    private fun pay(from: Player, to: Player, baseAmount: Int) {
        var amount = baseAmount
        if (to.doubleNextToll) {
            amount *= 2
            to.doubleNextToll = false
        }
        while (from.gold < amount) {
            val h = holdingsOf(from).maxWithOrNull(compareBy({ it.tier }, { it.space.price })) ?: break
            if (h.tier > 0) {
                h.tier--
                from.gold += rules.upgradeCosts[h.tier] / 2
                say("${from.name} sells an upgrade at ${h.space.name}")
            } else {
                h.ownerId = null
                h.garrison.forEach { from.discard.addAll(it.cards) }
                h.garrison.clear()
                from.gold += h.space.price / 2
                say("${from.name} sells ${h.space.name}")
            }
        }
        val paid = minOf(amount, from.gold)
        from.gold -= paid
        to.gold += paid
        say("${from.name} pays $paid gold toll to ${to.name}")
    }

    private fun draw(p: Player, count: Int) {
        repeat(count) {
            if (p.deck.isEmpty()) {
                if (p.discard.isEmpty()) return
                p.deck.addAll(p.discard.shuffled(rng))
                p.discard.clear()
            }
            p.hand.add(p.deck.removeFirst())
        }
    }

    private fun refillMarket() {
        while (market.size < rules.marketRowSize && marketPile.isNotEmpty()) market.add(marketPile.removeFirst())
    }

    private fun toMain() {
        phase = Phase.MAIN
        decision = null
    }

    private fun checkWin() {
        val p = current
        if (renown(p) >= rules.renownToWin) {
            winner = p
            phase = Phase.GAME_OVER
            say("${p.name} reaches ${renown(p)} Renown and wins!")
        }
    }

    private fun finishByRenown() {
        winner = players.maxWith(compareBy({ renown(it) }, { it.gold }))
        phase = Phase.GAME_OVER
        say("The game ends. ${winner!!.name} has the most Renown (${renown(winner!!)}) and wins!")
    }

    private fun expectPhase(expected: Phase) {
        if (phase != expected) throw IllegalMoveException("Not allowed now (phase is $phase)")
    }

    private fun handCard(p: Player, uid: Int) =
        p.hand.firstOrNull { it.uid == uid } ?: throw IllegalMoveException("That card is not in your hand")

    private fun ownHolding(p: Player, index: Int?): HoldingState {
        val h = index?.let { holdings[it] } ?: throw IllegalMoveException("Choose one of your Holdings")
        if (h.ownerId != p.id) throw IllegalMoveException("${h.space.name} is not yours")
        return h
    }

    private fun rivalHolding(p: Player, index: Int?): HoldingState {
        val h = index?.let { holdings[it] } ?: throw IllegalMoveException("Choose a rival's Holding")
        if (h.ownerId == null || h.ownerId == p.id) throw IllegalMoveException("${h.space.name} is not a rival's")
        return h
    }

    private fun ownUnit(p: Player, creatureUid: Int?): Pair<HoldingState, GarrisonUnit> {
        for (h in holdingsOf(p)) {
            val unit = h.garrison.firstOrNull { it.creature.uid == creatureUid }
            if (unit != null) return h to unit
        }
        throw IllegalMoveException("Choose one of your garrisoned creatures")
    }

    private fun newCard(def: CardDef) = Card(nextUid++, def)

    private fun say(line: String) {
        log += line
    }
}
