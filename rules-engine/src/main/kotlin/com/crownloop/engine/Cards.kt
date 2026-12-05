package com.crownloop.engine

/** The four card families from the design doc. */
enum class CardType { CREATURE, EQUIPMENT, SPELL, SUPPORT }

/** What a card asks for when it is played. */
enum class TargetKind {
    /** No target needed. */
    NONE,

    /** One of your own Holdings (creatures garrison there). */
    OWN_HOLDING,

    /** A creature garrisoned on one of your Holdings. */
    OWN_GARRISON_UNIT,

    /** A Holding owned by a rival. */
    RIVAL_HOLDING,

    /** Another card in your hand (used by Purge). */
    CARD_IN_HAND,
}

/** One-shot effects a card produces when played. Creatures and equipment use their stats instead. */
sealed interface Effect {
    data class GainGold(val amount: Int) : Effect
    data class Draw(val count: Int) : Effect

    /** Gold equal to the Holdings you own, up to [max]. */
    data class GoldPerHolding(val max: Int) : Effect

    /** Your next Holding upgrade this turn costs [amount] less. */
    data class UpgradeDiscount(val amount: Int) : Effect

    /** Add [amount] spaces to your next roll. Only useful before rolling. */
    data class ExtraMove(val amount: Int) : Effect

    /** Lower a rival Holding by one tier (a Camp cannot drop further). */
    data object LowerTier : Effect

    /** The next toll you collect is doubled. */
    data object DoubleNextToll : Effect

    /** Deal [amount] damage to the garrison of a rival Holding. */
    data class DamageGarrison(val amount: Int) : Effect

    /** Add [amount] Power to your challenge this turn. */
    data class ChallengePower(val amount: Int) : Effect

    /** Remove a card in your hand from the game, thinning your deck. */
    data object TrashCard : Effect
}

data class CardDef(
    val id: String,
    val name: String,
    val type: CardType,
    val cost: Int,
    val text: String,
    val power: Int = 0,
    val health: Int = 0,
    val effects: List<Effect> = emptyList(),
    /** Creatures default to garrisoning one of your Holdings. */
    val target: TargetKind = if (type == CardType.CREATURE) TargetKind.OWN_HOLDING else TargetKind.NONE,
    /** How many copies go into the shared Market pile. Starter cards use 0. */
    val marketCopies: Int = 0,
)

/** A physical copy of a card. [uid] is unique within one game. */
data class Card(val uid: Int, val def: CardDef) {
    override fun toString() = "${def.name}#$uid"
}

/**
 * The prototype card set. Names and effects are placeholders to playtest the rules, not final content.
 * Card data lives here in code for milestone 1; it moves to JSON files once the app needs to load it.
 */
object CardLibrary {
    // Starter cards
    val COIN_POUCH = CardDef("coin_pouch", "Coin Pouch", CardType.SUPPORT, 0, "+1 gold.", effects = listOf(Effect.GainGold(1)))
    val VILLAGE_MILITIA = CardDef("village_militia", "Village Militia", CardType.CREATURE, 1, "A humble defender.", power = 1, health = 1)

    // Support
    val STEWARD = CardDef("steward", "Steward", CardType.SUPPORT, 3, "+2 gold. Draw 1 card.",
        effects = listOf(Effect.GainGold(2), Effect.Draw(1)), marketCopies = 6)
    val MERCHANT_CARAVAN = CardDef("merchant_caravan", "Merchant Caravan", CardType.SUPPORT, 5, "+3 gold.",
        effects = listOf(Effect.GainGold(3)), marketCopies = 5)
    val TAX_COLLECTOR = CardDef("tax_collector", "Tax Collector", CardType.SUPPORT, 4, "+1 gold per Holding you own (max 4).",
        effects = listOf(Effect.GoldPerHolding(4)), marketCopies = 4)
    val MASONS_GUILD = CardDef("masons_guild", "Mason's Guild", CardType.SUPPORT, 3, "+1 gold. Your next upgrade this turn costs 3 less.",
        effects = listOf(Effect.GainGold(1), Effect.UpgradeDiscount(3)), marketCopies = 4)
    val SCOUTS_REPORT = CardDef("scouts_report", "Scout's Report", CardType.SUPPORT, 2, "Draw 2 cards.",
        effects = listOf(Effect.Draw(2)), marketCopies = 4)
    val PURGE = CardDef("purge", "Purge", CardType.SUPPORT, 2, "Remove a card in your hand from the game.",
        effects = listOf(Effect.TrashCard), target = TargetKind.CARD_IN_HAND, marketCopies = 4)

    // Creatures
    val WANDERING_DUELIST = CardDef("wandering_duelist", "Wandering Duelist", CardType.CREATURE, 3, "Quick with a blade.",
        power = 3, health = 2, marketCopies = 6)
    val STONE_WARDEN = CardDef("stone_warden", "Stone Warden", CardType.CREATURE, 4, "Hard to move.",
        power = 1, health = 5, marketCopies = 5)
    val SHIELD_MAIDEN = CardDef("shield_maiden", "Shield Maiden", CardType.CREATURE, 4, "Balanced fighter.",
        power = 2, health = 4, marketCopies = 5)
    val WAR_BEAR = CardDef("war_bear", "War Bear", CardType.CREATURE, 6, "Big, angry, loyal.",
        power = 5, health = 4, marketCopies = 4)
    val HILL_GIANT = CardDef("hill_giant", "Hill Giant", CardType.CREATURE, 8, "Wins most arguments.",
        power = 7, health = 6, marketCopies = 2)

    // Equipment
    val IRON_BUCKLER = CardDef("iron_buckler", "Iron Buckler", CardType.EQUIPMENT, 2, "Attach to a creature: +2 Health.",
        health = 2, target = TargetKind.OWN_GARRISON_UNIT, marketCopies = 5)
    val EMBER_BLADE = CardDef("ember_blade", "Ember Blade", CardType.EQUIPMENT, 3, "Attach to a creature: +2 Power.",
        power = 2, target = TargetKind.OWN_GARRISON_UNIT, marketCopies = 5)
    val KNIGHTS_MAIL = CardDef("knights_mail", "Knight's Mail", CardType.EQUIPMENT, 5, "Attach to a creature: +1 Power, +3 Health.",
        power = 1, health = 3, target = TargetKind.OWN_GARRISON_UNIT, marketCopies = 3)

    // Spells
    val GALE_STEP = CardDef("gale_step", "Gale Step", CardType.SPELL, 2, "Before you roll: move 2 extra spaces.",
        effects = listOf(Effect.ExtraMove(2)), marketCopies = 4)
    val COLLAPSE = CardDef("collapse", "Collapse", CardType.SPELL, 4, "Lower a rival Holding by one tier.",
        effects = listOf(Effect.LowerTier), target = TargetKind.RIVAL_HOLDING, marketCopies = 4)
    val GILDED_TOLL = CardDef("gilded_toll", "Gilded Toll", CardType.SPELL, 3, "The next toll you collect is doubled.",
        effects = listOf(Effect.DoubleNextToll), marketCopies = 3)
    val FIREBURST = CardDef("fireburst", "Fireburst", CardType.SPELL, 4, "Deal 3 damage to a rival Holding's garrison.",
        effects = listOf(Effect.DamageGarrison(3)), target = TargetKind.RIVAL_HOLDING, marketCopies = 4)
    val BATTLE_HYMN = CardDef("battle_hymn", "Battle Hymn", CardType.SPELL, 3, "+3 Power to your challenge this turn.",
        effects = listOf(Effect.ChallengePower(3)), marketCopies = 4)

    val all: List<CardDef> = listOf(
        COIN_POUCH, VILLAGE_MILITIA,
        STEWARD, MERCHANT_CARAVAN, TAX_COLLECTOR, MASONS_GUILD, SCOUTS_REPORT, PURGE,
        WANDERING_DUELIST, STONE_WARDEN, SHIELD_MAIDEN, WAR_BEAR, HILL_GIANT,
        IRON_BUCKLER, EMBER_BLADE, KNIGHTS_MAIL,
        GALE_STEP, COLLAPSE, GILDED_TOLL, FIREBURST, BATTLE_HYMN,
    )

    fun byId(id: String): CardDef = all.first { it.id == id }
}
