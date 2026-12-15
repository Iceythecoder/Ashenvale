package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object ArmourOfTheDark {
    private val defenceKeys = 5..9
    private val offenceKeys = (0..4).toSet() + setOf(10, 11, 189, 299)
    val wearRequirements = with(ParamMapper.item) {
        mapOf(
            PRIMARY_SKILL to 0, PRIMARY_LEVEL to 15, // Attack
            SECONDARY_SKILL to 1, SECONDARY_LEVEL to 15, // Defence
            TERTIARY_SKILL to 2, TERTIARY_LEVEL to 15, // Strength
            QUATERNARY_SKILL to 3, QUATERNARY_LEVEL to 15, // Hitpoints
            FIFTH_SKILL to 5, FIFTH_LEVEL to 15, // Prayer
        )
    }
    private val palette = mapOf(
        0 to 4, 4 to 12, 8 to 17, 12 to 22, 16 to 30,
        7322 to 16, 7331 to 25, 7339 to 34, 10392 to 15,
        8734 to 789, 8739 to 800, 8753 to 814,
    )

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        piece(load, 31014, "Full helm of the dark", 29560, 12486, 1163),
        piece(load, 31015, "Protection of the dark", 29562, 10551, 1127, extraStrength = 1),
        piece(load, 31016, "Greaves of the dark", 29564, 11834, 1079),
    )

    private fun piece(
        load: (Int) -> ItemType,
        customId: Int,
        customName: String,
        visual: Int,
        offence: Int,
        defence: Int,
        extraStrength: Int = 0,
    ): ItemType {
        val attackStats = load(offence).params.orEmpty().filterKeys { it in offenceKeys }
        val defenceStats = load(defence).params.orEmpty().filterKeys { it in defenceKeys }
        return load(visual).apply {
            id = customId
            name = customName
            examine = "Black and crimson armour. Increases damage dealt to vampyres by 2.5%."
            noteLinkId = -1
            placeholderLink = -1
            params = params.orEmpty().filterKeys { it !in offenceKeys && it !in defenceKeys } +
                attackStats + defenceStats + wearRequirements
            if (extraStrength != 0) {
                val key = ParamMapper.item.MELEE_STRENGTH
                params = params.orEmpty() + (key to ((attackStats[key] as? Int ?: 0) + extraStrength))
            }
            originalColours = palette.keys.toMutableList()
            modifiedColours = palette.values.toMutableList()
        }
    }
}
