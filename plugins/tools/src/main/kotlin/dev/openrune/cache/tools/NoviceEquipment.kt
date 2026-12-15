package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType

internal object NoviceEquipment {
    const val STAFF_ID = 31024
    private const val BLACK = 12
    private const val DARK_GREY = 26
    private const val GREY = 49
    private const val SILVER = 67

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(7396).novice(31017, "Novice hat", 38814 to GREY, 24 to BLACK),
        load(7392).novice(31018, "Novice robe top", 8741 to GREY, 24 to BLACK),
        load(7388).novice(31019, "Novice robe bottom", 25238 to GREY, 24 to BLACK),
        load(4097).novice(31020, "Novice footwraps", 39463 to GREY, 48006 to BLACK),
        load(4095).novice(31021, "Novice gloves", 39009 to GREY, 40918 to BLACK, 38077 to DARK_GREY, 40384 to SILVER),
        WarriorQuestItems.growingStrengthAmulet(load).novice(
            31022, "Amulet of novice beginnings",
        ),
        load(13124).novice(
            31023, "Novice cloak",
            8 to 8, 12 to 12, 16 to 16,
            43034 to 8, 43043 to 12, 43059 to DARK_GREY, 43072 to GREY, 43183 to GREY,
            43282 to 12, 43286 to 16, 43292 to DARK_GREY, 43406 to DARK_GREY, 43530 to GREY,
            47533 to 15, 47653 to GREY, 47657 to SILVER, 47772 to GREY, 47777 to SILVER,
            48020 to DARK_GREY, 48049 to GREY, 48053 to GREY, 49083 to GREY, 50109 to SILVER,
        ).apply {
            interfaceOptions = mutableListOf(null, "Wear", null, null, "Drop")
            subops = null
            params = params.orEmpty().filterKeys { it != 451 && it != 452 }
        },
        load(3840).novice(31034, "Blessed novice book", 5018 to GREY, 61 to BLACK, 10351 to SILVER, 11177 to 89).apply {
            examine = "A grey prayer book with a black binding."
            interfaceOptions = mutableListOf(null, "Wield", null, null, "Drop")
            subops = null
            params = params.orEmpty().filterKeys { it != 451 }
        },
        load(1381).novice(STAFF_ID, "Novice elemental staff", 7073 to GREY, 61 to BLACK, 43117 to SILVER).apply {
            examine = "Supplies all runes for Wind Strike, Water Strike and Earth Strike while wielded."
        },
    )

    private fun ItemType.novice(id: Int, name: String, vararg palette: Pair<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = "Part of the Novice equipment set."
        noteLinkId = -1
        placeholderLink = -1
        if (palette.isNotEmpty()) {
            originalColours = palette.map { it.first }.toMutableList()
            modifiedColours = palette.map { it.second }.toMutableList()
        }
    }
}
