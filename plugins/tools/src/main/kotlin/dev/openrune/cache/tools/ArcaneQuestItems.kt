package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object ArcaneQuestItems {
    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(20223).reward(
            31035, "Blessing of the arcane growth", "+1 Prayer and +5% Magic damage.",
            mapOf(0 to 43931, 5450 to 19, 5551 to 44081, 5563 to 43966, 5665 to 43953, 43924 to 15),
        ).apply {
            params = mapOf(ParamMapper.item.PRAYER_BONUS to 1, ParamMapper.item.MAGIC_DAMAGE_STRENGTH to 50)
        },
        load(20223).reward(
            31036, "Blessing of the arcane growth", "+2 Prayer and +2.5% Magic damage.",
            mapOf(0 to 94, 5450 to 23, 5551 to 80, 5563 to 108, 5665 to 92, 43924 to 29),
        ).apply {
            params = mapOf(ParamMapper.item.PRAYER_BONUS to 2, ParamMapper.item.MAGIC_DAMAGE_STRENGTH to 25)
        },
        load(6731).reward(
            31037, "Ring of the lost arcane", "Adds 1 damage to positive magic hits.",
            mapOf(
                127 to 86, 2613 to 27, 3639 to 42, 4661 to 20, 5698 to 31, 6845 to 58,
                6850 to 65, 6854 to 74, 6862 to 79, 6984 to 22, 7104 to 48, 7516 to 37,
                7869 to 60, 10471 to 28,
            ),
        ).apply { params = emptyMap() },
        sigil(load(26125), 31038, "Arcane destruction", "Empowers your next cast with three destructive bolts."),
        sigil(load(26125), 31039, "Divine flash heal", "Empowers your next cast with three healing bolts."),
        sigil(load(26125), 31040, "Vampyric Bleed", "Replays your last Rapid Strike's damage over six hits."),
        sigil(load(26125), 31050, "Offensive Charge", "Charge up to ten tiles and root your target."),
        sigil(load(26125), 31064, "Ice Blizzard", "Slow and damage enemies in a five-by-five area."),
        sigil(load(26125), 31065, "Dragon's Breath", "Burn enemies in a four-tile cone."),
        sigil(load(26125), 31066, "Arcane Implosion", "Draw enemies into a volatile singularity."),
        sigil(load(26125), 31067, "Consecration", "Bless ground to heal allies and damage enemies."),
        sigil(load(26125), 31068, "Divine Radiance", "Release a burst of healing and holy damage."),
        sigil(load(26125), 31069, "Divine Covenant", "Protect your party before releasing a holy explosion."),
    )

    private fun sigil(item: ItemType, id: Int, name: String, description: String) =
        item.reward(id, name, description, emptyMap()).apply {
            params = emptyMap()
            interfaceOptions = mutableListOf("Activate", null, null, null, "Drop")
            dropOptionIndex = -2
            subops = null
        }

    private fun ItemType.reward(id: Int, name: String, description: String, palette: Map<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = description
        noteLinkId = -1
        placeholderLink = -1
        originalColours = palette.keys.toMutableList()
        modifiedColours = palette.values.toMutableList()
    }
}
