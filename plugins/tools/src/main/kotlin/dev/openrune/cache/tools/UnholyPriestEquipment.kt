package dev.openrune.cache.tools

import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.data.ParamMapper

internal object UnholyPriestEquipment {
    const val STAFF_ID = 31049
    private const val BLACK = 12
    private const val CHARCOAL = 23
    private const val GREY = 37
    private const val CRIMSON = 927
    private const val EYE_RED = 947
    private const val DEEP_RED = 914
    private const val SILVER = 83
    private val wieldRequirements = with(ParamMapper.item) {
        setOf(PRIMARY_SKILL, PRIMARY_LEVEL, SECONDARY_SKILL, SECONDARY_LEVEL, TERTIARY_SKILL, TERTIARY_LEVEL,
            QUATERNARY_SKILL, QUATERNARY_LEVEL, FIFTH_SKILL, FIFTH_LEVEL)
    }

    fun definitions(load: (Int) -> ItemType): List<ItemType> = listOf(
        load(19997).unholy(31041, "Unholy wraps of flowing blood",
            107 to BLACK, 127 to CHARCOAL, 4550 to GREY, 12221 to CRIMSON, 38408 to DEEP_RED, 40214 to CHARCOAL),
        load(12598).unholy(31042, "Unholy sandals of flowing blood",
            127 to BLACK, 7442 to SILVER, 12221 to CRIMSON, 38408 to DEEP_RED, 40214 to CHARCOAL),
        load(29566).unholy(31043, "Hood of the unholy pact",
            0 to EYE_RED, 398 to CHARCOAL, 528 to CRIMSON, 532 to DEEP_RED, 4550 to GREY,
            58522 to CHARCOAL, 59540 to CRIMSON, 59660 to DEEP_RED),
        load(29568).unholy(31044, "Robes of the unholy pact",
            0 to BLACK, 398 to DEEP_RED, 532 to CRIMSON, 5276 to BLACK, 5281 to CHARCOAL,
            5301 to GREY, 6699 to CRIMSON, 58522 to SILVER),
        load(29570).unholy(31045, "Robe bottoms of the unholy pact",
            0 to BLACK, 272 to DEEP_RED, 398 to CHARCOAL, 532 to CRIMSON, 5276 to BLACK,
            5281 to CHARCOAL, 6695 to DEEP_RED, 6699 to CRIMSON, 58522 to GREY),
        load(24725).unholy(31046, "Amulet of the unholy pact",
            2167 to SILVER, 8107 to BLACK, 8412 to CHARCOAL, 9160 to DEEP_RED, 40747 to BLACK,
            40759 to DEEP_RED, 40865 to CRIMSON),
        load(26490).unholy(31047, "Grimoire of the unholy pact",
            29093 to BLACK, 29101 to CHARCOAL, 29235 to CRIMSON, 29491 to CRIMSON,
            43082 to GREY, 43156 to BLACK, 43166 to CHARCOAL).apply {
            interfaceOptions[4] = "Drop"
        },
        load(21793).unholy(31048, "Cape of the unholy pact",
            24474 to CRIMSON, 25505 to CHARCOAL, 33449 to DEEP_RED, 33562 to GREY,
            33569 to BLACK, 34582 to SILVER),
        load(22296).unholy(STAFF_ID, "Staff of unending despair",
            49 to BLACK, 57 to CHARCOAL, 78 to GREY, 94 to SILVER, 103 to SILVER,
            4762 to DEEP_RED, 6854 to CRIMSON, 6864 to CHARCOAL, 38329 to CRIMSON).apply {
            examine = "Supplies all runes for Wind Strike, Water Strike and Earth Strike while wielded."
        },
    )

    private fun ItemType.unholy(id: Int, name: String, vararg palette: Pair<Int, Int>) = apply {
        this.id = id
        this.name = name
        examine = "Priest equipment from the Unholy Pact."
        noteLinkId = -1
        placeholderLink = -1
        params = params.orEmpty().filterKeys { it !in wieldRequirements }
        originalColours = palette.map { it.first }.toMutableList()
        modifiedColours = palette.map { it.second }.toMutableList()
    }
}
