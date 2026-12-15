package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType

internal object BlessedNoviceEquipment {
    private const val BLACK = 12
    private const val CHARCOAL = 21
    private const val GREY = 49
    private const val SILVER_GREY = 56

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(9761).blessed(31025, "Blessed novice hood", 960 to GREY, 22464 to BLACK, 43968 to CHARCOAL),
        // The trimmed meshes add separate cuff and hem faces to the monk robe geometry.
        load(23303).blessed(31026, "Blessed novice robes", 8741 to GREY, 24 to BLACK).apply {
            params = load(1035).params
        },
        load(23306).blessed(31027, "Blessed novice bottoms", 25238 to GREY, 24 to BLACK).apply {
            params = load(1033).params
        },
        load(29874).blessed(31028, "Blessed novice sandals", 4 to SILVER_GREY, 41364 to GREY, 41488 to BLACK),
        load(20086).blessed(31029, "Blessed wraps", 7510 to GREY, 8381 to BLACK, 14387 to SILVER_GREY),
    )

    private fun ItemType.blessed(id: Int, name: String, vararg palette: Pair<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = "Part of the Blessed Novice equipment set."
        noteLinkId = -1
        placeholderLink = -1
        originalColours = palette.map { it.first }.toMutableList()
        modifiedColours = palette.map { it.second }.toMutableList()
    }
}
