package org.alter.plugins.content.areas.draynor

internal object PriestDraynorRewards {
    val staff = "item.staff_of_unending_despair" to "Staff of unending despair"
    val robes = listOf(
        "item.hood_of_the_unholy_pact" to "Hood of the unholy pact",
        "item.robes_of_the_unholy_pact" to "Robes of the unholy pact",
        "item.robe_bottoms_of_the_unholy_pact" to "Robe bottoms of the unholy pact",
    )
    val wrapsAndSandals = listOf(
        "item.unholy_wraps_of_flowing_blood" to "Unholy wraps of flowing blood",
        "item.unholy_sandals_of_flowing_blood" to "Unholy sandals of flowing blood",
    )
    val pactAccessories = listOf(
        "item.amulet_of_the_unholy_pact" to "Amulet of the unholy pact",
        "item.cape_of_the_unholy_pact" to "Cape of the unholy pact",
        "item.grimoire_of_the_unholy_pact" to "Grimoire of the unholy pact",
    )
    val all = listOf(staff) + robes + wrapsAndSandals + pactAccessories
}
