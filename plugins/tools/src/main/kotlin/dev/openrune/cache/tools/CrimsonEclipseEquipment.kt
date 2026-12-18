package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object CrimsonEclipseEquipment {
    private const val BLACK = 12
    private const val CHARCOAL = 23
    private const val GREY = 37
    private const val RED = 927
    private const val DARK_RED = 914

    private val sourceRequirements = with(ParamMapper.item) {
        setOf(PRIMARY_SKILL, PRIMARY_LEVEL, SECONDARY_SKILL, SECONDARY_LEVEL)
    }

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(29010).crimson(31059, "Crimson Eclipse helm",
            5910 to DARK_RED, 6693 to RED, 6969 to BLACK, 6978 to CHARCOAL, 6988 to GREY,
            7085 to RED, 26772 to BLACK, 26780 to CHARCOAL, 26785 to GREY, 26892 to BLACK),
        load(29004).crimson(31060, "Crimson Eclipse chestplate",
            5524 to BLACK, 5648 to CHARCOAL, 5772 to CHARCOAL, 5910 to DARK_RED, 5921 to RED,
            6024 to GREY, 6693 to RED, 6703 to DARK_RED, 6969 to BLACK, 7085 to RED,
            26776 to CHARCOAL, 26780 to GREY),
        load(29007).crimson(31061, "Crimson Eclipse tassets",
            5524 to BLACK, 5772 to CHARCOAL, 5910 to DARK_RED, 6024 to CHARCOAL, 6435 to DARK_RED,
            6439 to RED, 6554 to DARK_RED, 6693 to RED, 6703 to DARK_RED, 7085 to RED,
            26776 to CHARCOAL, 26780 to GREY),
        load(29286).crimson(31062, "Crimson Eclipse boots",
            61 to GREY, 1573 to RED, 3350 to GREY, 3470 to BLACK, 3604 to CHARCOAL,
            7690 to DARK_RED, 9434 to BLACK),
        load(2491).crimson(31063, "Crimson Eclipse vambraces",
            8472 to BLACK, 8720 to RED, 22416 to CHARCOAL),
    )

    private fun ItemType.crimson(id: Int, name: String, vararg palette: Pair<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = "Hunter armour awarded for defending Draynor."
        noteLinkId = -1
        placeholderLink = -1
        params = params.orEmpty().filterKeys { it !in sourceRequirements }
        originalColours = palette.map { it.first }.toMutableList()
        modifiedColours = palette.map { it.second }.toMutableList()
    }
}
