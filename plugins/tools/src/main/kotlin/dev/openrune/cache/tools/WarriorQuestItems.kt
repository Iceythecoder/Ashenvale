package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object WarriorQuestItems {
    private const val MELEE_STRENGTH = 10
    private val equipmentBonuses = (0..11).toSet() + setOf(189, 299)
    private val requirements = setOf(434, 436, 435, 437, 191, 613, 579, 614)

    fun definitions(load: (Int) -> ItemType): List<ItemType> {
        val runeBootsBonuses = load(4131).params.orEmpty().filterKeys { it in equipmentBonuses }
        return listOf(
            load(6568).reward(31005, "Squire's cloak", "A black cloak worn by aspiring warriors.").apply {
                increaseStrength()
                recolour(20 to 4, 22 to 5, 272 to 6, 920 to 3, 937 to 7, 43057 to 5)
            },
            growingStrengthAmulet(load),
            load(9006).reward(31007, "Squire's stompers", "Sturdy black boots made for an aspiring warrior.").apply {
                params = params.orEmpty().filterKeys { it !in equipmentBonuses } + runeBootsBonuses
                recolour(53 to 5, 61 to 7, 920 to 3, 5648 to 4, 6674 to 5, 7700 to 6)
            },
            load(7457).reward(31008, "Squire's gauntlets", "Black gauntlets worn by promising young warriors.").apply {
                params = params.orEmpty().filterKeys { it !in equipmentBonuses } + runeBootsBonuses
            },
            load(20223).reward(31009, "Blessing of growing strength", "An unholy blessing imbued with growing strength.").apply {
                increaseStrength()
            },
            load(6735).reward(31010, "Ring of the growing strength", "A black ring worn by an aspiring warrior.").apply {
                params = params.orEmpty().filterKeys { it !in equipmentBonuses } + (MELEE_STRENGTH to 1)
                // Every face colour from the warrior ring model, mapped to dark neutral shades.
                val ringColours = intArrayOf(4531, 6445, 7737, 7857, 8765, 8902, 9926, 11840, 12108,
                    12492, 13000, 14437, 14521, 14678, 15405, 28744, 29803, 37084)
                recolour(*ringColours.map { it to (4 + (it and 0x7F) / 12) }.toTypedArray())
            },
            load(1323).reward(31011, "Goblin destroyer", "An iron scimitar with a black hilt and trimmed blade.").apply {
                inventoryModel = GoblinDestroyerModels.INVENTORY
                maleModel0 = GoblinDestroyerModels.EQUIPPED
                femaleModel0 = GoblinDestroyerModels.EQUIPPED
                params = params.orEmpty().filterKeys { it !in equipmentBonuses } +
                    load(1333).params.orEmpty().filterKeys { it in equipmentBonuses } +
                    mapOf(
                        ParamMapper.item.PRIMARY_SKILL to 0, // Attack
                        ParamMapper.item.PRIMARY_LEVEL to 10,
                        ParamMapper.item.SECONDARY_SKILL to 2, // Strength
                        ParamMapper.item.SECONDARY_LEVEL to 10,
                    )
                increaseStrength()
                recolour(61 to 33, 9152 to 7, 6032 to 11)
            },
            load(26125).reward(31012, "Rapid Strike", "A reusable sigil that unleashes five melee strikes in one burst.").apply {
                params = emptyMap()
                interfaceOptions = mutableListOf("Activate", null, null, null, "Drop")
                dropOptionIndex = -2
                subops = null
            },
            load(6746).reward(31013, "Fang of the Dawn", "A black blade and crimson grip. Deals 5% more melee damage to vampyre bosses.").apply {
                inventoryModel = VampireSlasherModels.INVENTORY
                maleModel0 = VampireSlasherModels.EQUIPPED
                femaleModel0 = VampireSlasherModels.EQUIPPED
                val combatParams = equipmentBonuses + ParamMapper.item.ATTACK_RATE
                params = params.orEmpty().filterKeys { it !in combatParams } +
                    load(4587).params.orEmpty().filterKeys { it in combatParams }
                recolour(-18368 to 14, 11200 to 8)
            },
        )
    }

    fun growingStrengthAmulet(load: (Int) -> ItemType): ItemType =
        load(1725).reward(31006, "Amulet of growing strength", "A symbol of a warrior's growing strength.").apply {
            increaseStrength()
            recolour(127 to 5, 5916 to 127, 4882 to 127)
        }

    private fun ItemType.reward(id: Int, name: String, examine: String) = apply {
        this.id = id
        this.name = name
        this.examine = examine
        noteLinkId = -1
        placeholderLink = -1
        params = params.orEmpty().filterKeys { it !in requirements }
    }

    private fun ItemType.increaseStrength() {
        val bonus = params?.get(MELEE_STRENGTH) as? Int ?: 0
        params = params.orEmpty() + (MELEE_STRENGTH to bonus + 1)
    }

    private fun ItemType.recolour(vararg colours: Pair<Int, Int>) {
        originalColours = colours.map { it.first }.toMutableList()
        modifiedColours = colours.map { it.second }.toMutableList()
    }
}
