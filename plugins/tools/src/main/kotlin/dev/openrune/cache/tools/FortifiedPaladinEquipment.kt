package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object FortifiedPaladinEquipment {
    private const val BLACK = 12
    private const val CHARCOAL = 23
    private const val GREY = 37
    private const val SILVER = 83
    private const val CRIMSON = 947
    private const val DEEP_RED = 914

    private val wieldRequirements = with(ParamMapper.item) {
        setOf(PRIMARY_SKILL, PRIMARY_LEVEL, SECONDARY_SKILL, SECONDARY_LEVEL, TERTIARY_SKILL, TERTIARY_LEVEL,
            QUATERNARY_SKILL, QUATERNARY_LEVEL, FIFTH_SKILL, FIFTH_LEVEL)
    }

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(22326).fortified(31051, "Faceguard of fortified bleeding",
            0 to BLACK, 4550 to GREY, 6602 to DEEP_RED, 6709 to CRIMSON, 6736 to CRIMSON, 43294 to BLACK,
            59441 to BLACK, 59453 to CHARCOAL, 59466 to GREY),
        load(22327).fortified(31052, "Chestguard of fortified bleeding",
            3346 to DEEP_RED, 6602 to DEEP_RED, 6699 to CRIMSON, 6709 to CRIMSON, 6736 to CRIMSON, 43294 to BLACK,
            43299 to CHARCOAL, 43414 to GREY, 59441 to BLACK, 59453 to CHARCOAL, 59466 to GREY, 59474 to GREY),
        load(22328).fortified(31053, "Legplates of fortified bleeding",
            16 to DEEP_RED, 22 to CRIMSON, 6602 to DEEP_RED, 6699 to CRIMSON, 6709 to CRIMSON, 6736 to CRIMSON,
            43294 to BLACK, 43299 to CHARCOAL, 43303 to GREY, 54307 to BLACK, 59441 to BLACK, 59445 to BLACK,
            59453 to CHARCOAL, 59466 to GREY),
        load(11283).fortified(31054, "Bloodforge",
            28 to BLACK, 33 to CHARCOAL, 37 to CHARCOAL, 41 to GREY, 45 to GREY, 49 to GREY,
            57 to CHARCOAL, 74 to DEEP_RED, 78 to CRIMSON, 82 to CRIMSON, 86 to CRIMSON, 99 to DEEP_RED,
            103 to CRIMSON, 305 to BLACK, 3546 to DEEP_RED, 3776 to DEEP_RED, 3895 to CRIMSON, 3996 to CRIMSON),
        load(21733).fortified(31055, "Footplates of fortified bleeding",
            22 to CHARCOAL, 262 to DEEP_RED, 10283 to DEEP_RED, 10291 to CRIMSON),
        load(24417).fortified(31056, "Grandmace of fortified bleeding",
            20 to BLACK, 22 to BLACK, 24 to BLACK, 28 to CHARCOAL, 148 to DEEP_RED, 152 to DEEP_RED,
            154 to CRIMSON, 156 to CRIMSON, 278 to CRIMSON, 412 to DEEP_RED, 3346 to CHARCOAL, 5400 to GREY),
        load(9754).fortified(31057, "Cape of fortified bleeding",
            28 to BLACK, 37 to CHARCOAL, 49 to GREY, 55 to SILVER, 64 to SILVER, 175 to BLACK,
            6344 to DEEP_RED, 6352 to CRIMSON, 10337 to DEEP_RED, 10460 to CRIMSON, 10473 to CRIMSON, 41408 to BLACK,
            41416 to CHARCOAL, 41426 to GREY, 54183 to DEEP_RED, 54503 to CRIMSON, 57280 to BLACK),
        load(20366).fortified(31058, "Neckguard of fortified bleeding",
            24 to BLACK, 2254 to DEEP_RED, 3280 to CRIMSON, 5056 to CHARCOAL, 5214 to CHARCOAL, 5309 to DEEP_RED,
            5318 to CRIMSON, 5326 to CRIMSON, 7265 to DEEP_RED, 7376 to CRIMSON, 7380 to CRIMSON, 7384 to SILVER,),
    )

    private fun ItemType.fortified(id: Int, name: String, vararg palette: Pair<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = "Paladin equipment forged in Draynor."
        noteLinkId = -1
        placeholderLink = -1
        params = params.orEmpty().filterKeys { it !in wieldRequirements && it !in 451..453 }
        interfaceOptions[2] = null
        interfaceOptions[3] = null
        interfaceOptions[4] = "Drop"
        originalColours = palette.map { it.first }.toMutableList()
        modifiedColours = palette.map { it.second }.toMutableList()
    }
}
