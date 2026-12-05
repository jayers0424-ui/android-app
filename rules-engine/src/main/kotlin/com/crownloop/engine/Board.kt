package com.crownloop.engine

enum class CornerKind { WAYSTONE, BAZAAR, RIFT, SANCTUARY }

/** Region perks. Owning all three Holdings of a Region turns its perk on. */
enum class Region(val displayName: String, val perk: String) {
    THORNWOOD("Thornwood", "Your garrisoned creatures get +1 Health."),
    SALTMARSH("Saltmarsh", "Gain 1 gold whenever a rival passes through or lands in the Saltmarsh."),
    EMBERPEAKS("Emberpeaks", "Your spells grant +1 gold when played."),
    GOLDENREACH("Goldenreach", "+1 gold at the start of each of your turns."),
    MISTVALE("Mistvale", "Your Holdings get +1 Defense."),
    SKYCROWN("Skycrown", "Your upgrades cost 1 less."),
}

sealed interface Space {
    val index: Int
    val name: String

    data class Corner(override val index: Int, val kind: CornerKind) : Space {
        override val name get() = kind.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    data class Omen(override val index: Int) : Space {
        override val name get() = "Omen"
    }

    data class Holding(
        override val index: Int,
        override val name: String,
        val region: Region,
        val price: Int,
        val baseToll: Int,
    ) : Space
}

class Board(val spaces: List<Space>) {
    val size get() = spaces.size
    val holdings: List<Space.Holding> = spaces.filterIsInstance<Space.Holding>()

    fun holdingsIn(region: Region) = holdings.filter { it.region == region }
    fun holdingAt(index: Int): Space.Holding = spaces[index] as Space.Holding

    companion object {
        /**
         * The 28-space prototype board: corners at 0, 7, 14 and 21, 18 Holdings in 6 Regions, 6 Omen spaces.
         * Prices and tolls rise as you go around the loop.
         */
        fun standard(): Board {
            // H = holding, O = omen. Each side has 6 spaces between corners.
            val layout = listOf(
                "HHOHHH", // side 1: 5 Holdings, 1 Omen
                "HHOHHO", // side 2: 4 Holdings, 2 Omens
                "HHOHHH", // side 3
                "HHOHHO", // side 4
            )
            val names = listOf(
                "Bramble Hollow", "Thistle Gate", "Elder Grove",
                "Reedwatch", "Tide Mill", "Heron Steps",
                "Cinder Forge", "Ashen Pass", "Magma Rest",
                "Wheatfield Manor", "Sunmill", "Harvest Hall",
                "Fogbridge", "Lantern Moor", "Whisper Tarn",
                "Cloud Spire", "Storm Perch", "Starwatch",
            )
            val regions = Region.entries
            val spaces = mutableListOf<Space>()
            var holdingNo = 0
            val corners = CornerKind.entries
            for (side in 0 until 4) {
                spaces += Space.Corner(spaces.size, corners[side])
                for (c in layout[side]) {
                    if (c == 'O') {
                        spaces += Space.Omen(spaces.size)
                    } else {
                        val group = holdingNo / 3
                        spaces += Space.Holding(
                            index = spaces.size,
                            name = names[holdingNo],
                            region = regions[group],
                            price = 3 + group, // 3 to 8 gold
                            baseToll = 1 + group / 2, // 1 to 3 gold
                        )
                        holdingNo++
                    }
                }
            }
            check(spaces.size == 28 && holdingNo == 18)
            return Board(spaces)
        }
    }
}

/** Numbers to tune during playtesting. Defaults follow the design doc. */
data class Rules(
    val startingGold: Int = 5,
    /** Extra starting gold for each seat after the first, to offset first-player advantage. */
    val seatGoldBonus: Int = 3,
    val handSize: Int = 5,
    val passWaystoneGold: Int = 3,
    val renownToWin: Int = 20,
    val marketRowSize: Int = 6,
    /** Cost to go from tier i to tier i+1 (Camp to Outpost, Outpost to Keep, Keep to Citadel). */
    val upgradeCosts: List<Int> = listOf(4, 6, 9),
    /** Toll multiplier per tier: Camp, Outpost, Keep, Citadel. */
    val tollMultipliers: List<Int> = listOf(1, 2, 4, 7),
    val tierDefense: List<Int> = listOf(0, 1, 2, 4),
    val garrisonSlots: List<Int> = listOf(1, 1, 2, 3),
    /** Total Renown a Holding is worth at each tier. */
    val tierRenown: List<Int> = listOf(1, 2, 3, 5),
    val regionRenown: Int = 2,
    val bazaarDiscount: Int = 2,
    /** Safety stop so a stalled game always ends. */
    val maxTurns: Int = 300,
) {
    val maxTier get() = upgradeCosts.size
}
