package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType

internal object BloodTouchAmulet {
    fun definition(load: (Int) -> ItemType): ItemType = load(12436).apply {
        id = 31033
        name = "Amulet of the blood touch"
        examine = "A crimson loop with a black, blood-red tipped pendant."
        noteLinkId = -1
        placeholderLink = -1
        interfaceOptions = mutableListOf(null, "Wear", null, null, "Drop")
        subops = null

        val palette = mapOf(0 to 8, 24 to 19, 576 to 13, 594 to 812, 687 to 923, 43164 to 935)
        originalColours = palette.keys.toMutableList()
        modifiedColours = palette.values.toMutableList()
    }
}
