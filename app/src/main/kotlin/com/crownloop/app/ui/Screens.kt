package com.crownloop.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crownloop.app.GameViewModel
import com.crownloop.app.HUMAN_ID
import com.crownloop.engine.Card
import com.crownloop.engine.CardType
import com.crownloop.engine.CornerKind
import com.crownloop.engine.Decision
import com.crownloop.engine.Game
import com.crownloop.engine.Phase
import com.crownloop.engine.Space

@Composable
fun CrownloopApp(vm: GameViewModel) {
    CrownloopTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(Palette.table)
                .safeDrawingPadding(),
        ) {
            val game = vm.game
            if (game == null) StartScreen(onStart = vm::newGame) else GameScreen(vm, game, vm.version)
        }
    }
}

@Composable
private fun StartScreen(onStart: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("👑", fontSize = 72.sp)
        Text("Crownloop", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Palette.ink)
        Text(
            "Build your deck. Claim the loop. Reach 20 Renown first.",
            textAlign = TextAlign.Center,
            color = Palette.ink,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        for (rivals in 1..3) {
            ChunkyButton(
                text = if (rivals == 1) "Play vs 1 rival" else "Play vs $rivals rivals",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) { onStart(rivals) }
        }
    }
}

@Composable
private fun GameScreen(vm: GameViewModel, game: Game, version: Int) {
    Column(Modifier.fillMaxSize()) {
        PlayersBar(game, version)
        BoardView(
            game = game,
            version = version,
            highlightTargets = vm.selected != null,
            onSpaceTapped = vm::onSpaceTapped,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
        ) {
            CenterPanel(vm, game)
        }
        Text(
            vm.message ?: if (vm.aiThinking) "${game.current.name} is thinking..." else " ",
            color = Palette.ink,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
        )
        val me = game.players[HUMAN_ID]
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 6.dp),
        ) {
            items(me.hand.toList(), key = { it.uid }) { card ->
                CardView(card, selected = vm.selected == card, onClick = { vm.onCardTapped(card) })
            }
        }
        ActionBar(vm, game)
    }

    if (vm.showMarket) MarketDialog(vm, game)
    vm.inspected?.let { HoldingDialog(vm, game, it) }
    if (game.phase == Phase.GAME_OVER) GameOverDialog(vm, game)
}

@Composable
private fun PlayersBar(game: Game, version: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (p in game.players) {
            val active = p == game.current && game.phase != Phase.GAME_OVER
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Palette.players[p.id].copy(alpha = if (active) 1f else 0.45f))
                    .border(if (active) 3.dp else 1.dp, Palette.ink, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(p.name, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White, maxLines = 1)
                Text("💰${p.gold}  ⭐${game.renown(p)}", fontSize = 12.sp, color = Color.White)
            }
        }
    }
}

// ------------------------------------------------------------------ board

/** Maps a space index to (row, column) on an 8x8 grid, going clockwise from the bottom-right corner. */
private fun cellOf(i: Int): Pair<Int, Int> = when (i) {
    in 0..7 -> 7 to 7 - i
    in 8..14 -> 7 - (i - 7) to 0
    in 15..21 -> 0 to i - 14
    else -> i - 21 to 7
}

@Composable
private fun BoardView(
    game: Game,
    version: Int,
    highlightTargets: Boolean,
    onSpaceTapped: (Int) -> Unit,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val cell: Dp = maxWidth / 8
        for (space in game.board.spaces) {
            val (row, col) = cellOf(space.index)
            SpaceCell(
                game, space, highlightTargets,
                Modifier
                    .offset(x = cell * col, y = cell * row)
                    .size(cell)
                    .padding(1.dp)
                    .clickable { onSpaceTapped(space.index) },
            )
        }
        Box(
            Modifier
                .offset(cell, cell)
                .size(cell * 6)
                .padding(4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.parchment)
                .border(3.dp, Palette.ink, RoundedCornerShape(16.dp))
                .padding(8.dp),
        ) { center() }
    }
}

@Composable
private fun SpaceCell(game: Game, space: Space, highlight: Boolean, modifier: Modifier) {
    val holding = game.holdings[space.index]
    val bg = when (space) {
        is Space.Holding -> Palette.region(space.region)
        is Space.Corner -> Palette.gold
        is Space.Omen -> Color(0xFFE0E0E0)
    }
    val owner = holding?.ownerId
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .border(
                width = if (owner != null) 3.dp else 1.dp,
                color = owner?.let { Palette.players[it] } ?: Palette.ink,
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when (space) {
                is Space.Corner -> Text(cornerIcon(space.kind), fontSize = 16.sp)
                is Space.Omen -> Text("❓", fontSize = 14.sp)
                is Space.Holding -> {
                    Text(
                        space.name.substringBefore(' '),
                        fontSize = 7.sp,
                        lineHeight = 8.sp,
                        maxLines = 1,
                        color = Palette.ink,
                    )
                    val h = holding!!
                    Text(
                        if (h.ownerId == null) "${space.price}💰" else "★".repeat(h.tier + 1),
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = Palette.ink,
                    )
                    if (h.garrison.isNotEmpty()) Text("🛡${h.garrison.size}", fontSize = 7.sp, lineHeight = 8.sp)
                }
            }
            Row {
                for (p in game.players.filter { it.position == space.index }) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Palette.players[p.id])
                            .border(1.dp, Palette.ink, CircleShape),
                    )
                }
            }
        }
        if (highlight && holding != null) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.25f)))
        }
    }
}

private fun cornerIcon(kind: CornerKind) = when (kind) {
    CornerKind.WAYSTONE -> "🏁"
    CornerKind.BAZAAR -> "🛒"
    CornerKind.RIFT -> "🌀"
    CornerKind.SANCTUARY -> "⛪"
}

@Composable
private fun CenterPanel(vm: GameViewModel, game: Game) {
    Column(Modifier.fillMaxSize()) {
        val turnText = if (game.current.id == HUMAN_ID) "Your turn" else "${game.current.name}'s turn"
        Text("Round ${game.turnNumber} · $turnText", fontWeight = FontWeight.Bold, color = Palette.ink)
        if (game.lastRoll > 0) Text("🎲 Last roll: ${game.lastRoll}", fontSize = 12.sp, color = Palette.ink)

        val d = game.decision
        if (d != null && game.current.id == HUMAN_ID) {
            Spacer(Modifier.height(6.dp))
            when (d) {
                is Decision.Purchase -> {
                    Text("Claim ${game.holding(d.holding).space.name} for ${d.price} gold?", fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChunkyButton("Buy") { vm.act { buyHolding() } }
                        OutlinedButton(onClick = { vm.act { declineHolding() } }) { Text("Skip") }
                    }
                }
                is Decision.Toll -> {
                    val me = game.current
                    val power = me.hand.filter { it.def.type == CardType.CREATURE || it.def.type == CardType.EQUIPMENT }
                        .sumOf { it.def.power } + me.challengePower
                    Text(
                        "${game.holding(d.holding).space.name} belongs to a rival. " +
                            "Pay ${d.toll} gold, or challenge: your Power $power vs Defense ${d.defense}.",
                        fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChunkyButton("Pay ${d.toll}") { vm.act { payToll() } }
                        OutlinedButton(onClick = vm::challengeWithEverything) { Text("Fight!") }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (line in game.log.takeLast(6).reversed()) {
                Text("• $line", fontSize = 11.sp, lineHeight = 13.sp, color = Palette.ink)
            }
        }
    }
}

// ------------------------------------------------------------------ cards and actions

@Composable
fun CardView(card: Card, selected: Boolean = false, price: Int? = null, onClick: () -> Unit) {
    val def = card.def
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .width(96.dp)
            .height(140.dp)
            .offset(y = if (selected) (-8).dp else 0.dp)
            .clip(shape)
            .background(Palette.cardType(def.type))
            .border(if (selected) 4.dp else 2.dp, if (selected) Color(0xFF6A4CFF) else Palette.ink, shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Palette.cardIcon(def.type), fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text("${price ?: def.cost}💰", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(def.name, fontWeight = FontWeight.Black, fontSize = 12.sp, lineHeight = 13.sp, color = Palette.ink)
        if (def.type == CardType.CREATURE || def.type == CardType.EQUIPMENT) {
            Text("⚔${def.power}  ❤${def.health}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(def.text, fontSize = 10.sp, lineHeight = 11.sp, color = Palette.ink)
    }
}

@Composable
private fun ActionBar(vm: GameViewModel, game: Game) {
    val myTurn = game.current.id == HUMAN_ID && game.phase != Phase.GAME_OVER
    Row(
        Modifier
            .fillMaxWidth()
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(onClick = { vm.showMarket = true }, modifier = Modifier.weight(1f)) { Text("🛒 Market") }
        when {
            myTurn && game.phase == Phase.BEFORE_ROLL ->
                ChunkyButton("🎲 Roll", Modifier.weight(1f)) { vm.act { roll() } }
            myTurn && game.phase == Phase.MAIN ->
                ChunkyButton("End turn", Modifier.weight(1f)) { vm.endTurn() }
            else -> Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MarketDialog(vm: GameViewModel, game: Game) {
    val me = game.players[HUMAN_ID]
    val canBuy = game.current.id == HUMAN_ID && game.phase == Phase.MAIN
    AlertDialog(
        onDismissRequest = { vm.showMarket = false },
        confirmButton = { TextButton(onClick = { vm.showMarket = false }) { Text("Close") } },
        title = { Text("Market · you have ${me.gold} gold") },
        text = {
            Column {
                if (!canBuy) Text("You can buy after you move, during your turn.", fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(game.market.toList(), key = { it.uid }) { card ->
                        CardView(card, price = game.marketPrice(me, card)) {
                            val index = game.market.indexOf(card)
                            if (canBuy && index >= 0) vm.act { buyCard(index) }
                        }
                    }
                }
                Text("${game.marketPile.size} cards left in the pile", fontSize = 11.sp)
            }
        },
    )
}

@Composable
private fun HoldingDialog(vm: GameViewModel, game: Game, index: Int) {
    val h = game.holding(index)
    val me = game.players[HUMAN_ID]
    val tiers = listOf("Camp", "Outpost", "Keep", "Citadel")
    val owner = h.ownerId?.let { game.players[it].name } ?: "Nobody"
    val cost = if (h.ownerId == HUMAN_ID) game.upgradeCost(me, h) else null
    val canUpgrade = cost != null && game.current.id == HUMAN_ID && game.phase == Phase.MAIN && !me.upgradedThisTurn
    AlertDialog(
        onDismissRequest = { vm.inspected = null },
        confirmButton = {
            if (canUpgrade) {
                Button(onClick = { vm.act { upgrade(index) } }) { Text("Upgrade for $cost gold") }
            }
        },
        dismissButton = { TextButton(onClick = { vm.inspected = null }) { Text("Close") } },
        title = { Text(h.space.name) },
        text = {
            Column {
                Text("${h.space.region.displayName} region: ${h.space.region.perk}", fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text("Owner: $owner")
                Text("Level: ${tiers[h.tier]}  ·  Toll: ${game.toll(h)}  ·  Defense: ${game.defense(h)}")
                Text("Price: ${h.space.price} gold")
                if (h.garrison.isNotEmpty()) {
                    Text("Guards:")
                    h.garrison.forEach { u ->
                        val gear = u.equipment.joinToString { it.def.name }
                        Text("• ${u.creature.def.name} (⚔${u.power} ❤${game.unitHealth(h, u)})" +
                            if (gear.isNotEmpty()) " with $gear" else "", fontSize = 12.sp)
                    }
                }
            }
        },
    )
}

@Composable
private fun GameOverDialog(vm: GameViewModel, game: Game) {
    val won = game.winner?.id == HUMAN_ID
    AlertDialog(
        onDismissRequest = {},
        confirmButton = { Button(onClick = { vm.newGame(game.players.size - 1) }) { Text("Play again") } },
        dismissButton = { TextButton(onClick = vm::quit) { Text("Main menu") } },
        title = { Text(if (won) "👑 You win!" else "${game.winner?.name} wins") },
        text = {
            Column {
                game.players.sortedByDescending { game.renown(it) }.forEach {
                    Text("${it.name}: ${game.renown(it)} Renown, ${it.gold} gold")
                }
            }
        },
    )
}

@Composable
fun ChunkyButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, Palette.ink),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.gold, contentColor = Palette.ink),
    ) { Text(text, fontWeight = FontWeight.Black) }
}
