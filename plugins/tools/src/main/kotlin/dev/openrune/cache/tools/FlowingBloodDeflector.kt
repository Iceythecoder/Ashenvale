package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType

internal object FlowingBloodDeflector {
    fun definition(load: (Int) -> ItemType): ItemType = load(12954).apply {
        id = 31031
        name = "Deflector of the flowing blood"
        examine = "A black defender with a crimson grip and guard."
        noteLinkId = -1
        placeholderLink = -1

        val palette = mapOf(
            0 to 6, 924 to 9, 933 to 14, 935 to 17, 947 to 11, 960 to 21,
            28 to 793, 37 to 933, 334 to 15, 571 to 15, 43063 to 935, 43067 to 944,
        )
        originalColours = palette.keys.toMutableList()
        modifiedColours = palette.values.toMutableList()
    }
}
