package com.crownloop.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameTest {
    private fun newGame(seed: Long = 1) = Game(listOf("Ana", "Ben"), seed = seed)

    /** Places the current player on [index] and resolves that space, as if they had rolled there. */
    private fun landOn(game: Game, index: Int) {
        game.current.position = index
        game.resolveLanding(game.current)
    }

    private fun give(game: Game, player: Player, def: CardDef): Card {
        val card = Card(10_000 + player.hand.size + player.id * 100, def)
        player.hand.add(card)
        return card
    }

    @Test
    fun `players start with a 10 card deck, 5 in hand and starting gold`() {
        val g = newGame()
        for (p in g.players) {
            assertEquals(10, p.allCards.size)
            assertEquals(5, p.hand.size)
            assertEquals(g.rules.startingGold + p.id * g.rules.seatGoldBonus, p.gold)
        }
        assertEquals(6, g.market.size)
        assertEquals(Phase.BEFORE_ROLL, g.phase)
    }

    @Test
    fun `board has 28 spaces and 18 holdings in 6 regions of 3`() {
        val b = Board.standard()
        assertEquals(28, b.size)
        assertEquals(18, b.holdings.size)
        Region.entries.forEach { assertEquals(3, b.holdingsIn(it).size) }
    }

    @Test
    fun `passing the Waystone pays gold`() {
        val g = newGame()
        val p = g.current
        p.position = g.board.size - 1
        val before = p.gold
        g.roll()
        assertTrue(p.gold >= before + g.rules.passWaystoneGold)
    }

    @Test
    fun `buying a holding costs its price and gives Renown`() {
        val g = newGame()
        val p = g.current
        val h = g.board.holdings.first()
        landOn(g, h.index)
        val d = g.decision as Decision.Purchase
        assertEquals(h.price, d.price)
        g.buyHolding()
        assertEquals(p.id, g.holding(h.index).ownerId)
        assertEquals(g.rules.startingGold - h.price, p.gold)
        assertEquals(1, g.renown(p))
        assertEquals(Phase.MAIN, g.phase)
    }

    @Test
    fun `landing on a rival holding charges the toll by tier`() {
        val g = newGame()
        val (ana, ben) = g.players
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ben.id
        h.tier = 2
        landOn(g, h.space.index)
        val d = g.decision as Decision.Toll
        assertEquals(h.space.baseToll * 4, d.toll)
        val anaGold = ana.gold
        val benGold = ben.gold
        g.payToll()
        assertEquals(anaGold - d.toll, ana.gold)
        assertEquals(benGold + d.toll, ben.gold)
    }

    @Test
    fun `winning a challenge skips the toll and lowers the tier`() {
        val g = newGame()
        val (ana, ben) = g.players
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ben.id
        h.tier = 1 // defense 1
        landOn(g, h.space.index)
        val duelist = give(g, ana, CardLibrary.WANDERING_DUELIST)
        val gold = ana.gold
        val result = g.challenge(listOf(duelist.uid))
        assertTrue(result.attackerWon)
        assertEquals(0, h.tier)
        assertEquals(gold, ana.gold)
        assertTrue(duelist in ana.inPlay)
    }

    @Test
    fun `losing a challenge costs the toll plus one and garrison survives`() {
        val g = newGame()
        val (ana, ben) = g.players
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ben.id
        h.garrison.add(GarrisonUnit(Card(9000, CardLibrary.STONE_WARDEN)))
        landOn(g, h.space.index)
        val militia = give(g, ana, CardLibrary.VILLAGE_MILITIA)
        val gold = ana.gold
        val result = g.challenge(listOf(militia.uid))
        assertFalse(result.attackerWon)
        assertEquals(gold - (g.toll(h) + 1), ana.gold)
        assertEquals(1, h.garrison.size)
    }

    @Test
    fun `beating an undefended camp lets you capture it`() {
        val g = newGame()
        val (ana, ben) = g.players
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ben.id
        landOn(g, h.space.index)
        val duelist = give(g, ana, CardLibrary.WANDERING_DUELIST)
        val result = g.challenge(listOf(duelist.uid))
        assertTrue(result.captured)
        assertEquals(ana.id, h.ownerId)
    }

    @Test
    fun `defeated garrison creatures go back to their owner's discard pile`() {
        val g = newGame()
        val (ana, ben) = g.players
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ben.id
        h.tier = 2
        val militia = Card(9001, CardLibrary.VILLAGE_MILITIA)
        h.garrison.add(GarrisonUnit(militia))
        landOn(g, h.space.index)
        val bear = give(g, ana, CardLibrary.WAR_BEAR)
        g.challenge(listOf(bear.uid))
        assertTrue(h.garrison.isEmpty())
        assertTrue(militia in ben.discard)
    }

    @Test
    fun `a player short on gold sells upgrades to pay`() {
        val g = newGame()
        val (ana, ben) = g.players
        val mine = g.holding(g.board.holdings.last().index)
        mine.ownerId = ana.id
        mine.tier = 2
        val theirs = g.holding(g.board.holdings.first().index)
        theirs.ownerId = ben.id
        theirs.tier = 3
        ana.gold = 0
        landOn(g, theirs.space.index)
        g.payToll()
        assertTrue(mine.tier < 2 || mine.ownerId == null)
        assertTrue(ana.gold >= 0)
    }

    @Test
    fun `owning a full region adds region Renown`() {
        val g = newGame()
        val ana = g.current
        g.board.holdingsIn(Region.THORNWOOD).forEach { g.holding(it.index).ownerId = ana.id }
        assertTrue(g.ownsRegion(ana, Region.THORNWOOD))
        assertEquals(3 + g.rules.regionRenown, g.renown(ana))
    }

    @Test
    fun `creatures garrison only your own holdings with free slots`() {
        val g = newGame()
        val ana = g.current
        val h = g.holding(g.board.holdings.first().index)
        val a = give(g, ana, CardLibrary.SHIELD_MAIDEN)
        assertFailsWith<IllegalMoveException> { g.playCard(a.uid, h.space.index) }
        h.ownerId = ana.id
        g.playCard(a.uid, h.space.index)
        val b = give(g, ana, CardLibrary.STONE_WARDEN)
        assertFailsWith<IllegalMoveException> { g.playCard(b.uid, h.space.index) } // Camp has 1 slot
    }

    @Test
    fun `one upgrade per turn`() {
        val g = newGame()
        val ana = g.current
        val h = g.holding(g.board.holdings.first().index)
        h.ownerId = ana.id
        ana.gold = 50
        landOn(g, g.board.size - 7) // a corner: goes straight to the main phase
        g.upgrade(h.space.index)
        assertEquals(1, h.tier)
        assertFailsWith<IllegalMoveException> { g.upgrade(h.space.index) }
    }

    @Test
    fun `illegal actions leave the phase unchanged`() {
        val g = newGame()
        assertFailsWith<IllegalMoveException> { g.endTurn() }
        assertFailsWith<IllegalMoveException> { g.buyCard(0) }
        assertEquals(Phase.BEFORE_ROLL, g.phase)
        assertNull(g.winner)
    }

    @Test
    fun `AI games always finish with a winner and the same seed gives the same result`() {
        fun play(seed: Long): Pair<String, Int> {
            val g = Game(listOf("A", "B", "C"), seed = seed)
            val ai = GreedyAi()
            while (g.phase != Phase.GAME_OVER) ai.playTurn(g)
            return assertNotNull(g.winner).name to g.turnNumber
        }
        repeat(50) { seed -> play(seed.toLong()) }
        assertEquals(play(42), play(42))
    }
}
