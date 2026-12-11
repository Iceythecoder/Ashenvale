package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.container.ItemContainer
import org.alter.game.model.entity.Player

internal object WarriorStarterKit {
    private val claimed = AttributeKey<Boolean>("warrior_starter_kit_claimed")
    private val rewards = listOf(
        "item.squires_helm" to 1,
        "item.squires_platebody" to 1,
        "item.squires_platelegs" to 1,
        "item.squires_shield" to 1,
        "item.squires_sword" to 1,
        "item.lobster_noted" to 100,
        "item.super_combat_potion4_noted" to 10,
        "item.prayer_potion4" to 10,
    )

    fun grant(player: Player): Boolean {
        if (!player.isWarrior || player.attr[claimed] == true) return false

        val inventory = ItemContainer(player.inventory)
        val bank = ItemContainer(player.bank)
        var sentToBank = false
        for ((item, amount) in rewards) {
            val remaining = inventory.add(item, amount, assureFullInsertion = false).getLeftOver()
            if (remaining > 0) {
                if (!bank.add(item, remaining).hasSucceeded()) {
                    player.message("Free up inventory or bank space, then talk to the Lumbridge Guide for your Warrior kit.")
                    return false
                }
                sentToBank = true
            }
        }

        for (slot in 0 until inventory.capacity) player.inventory[slot] = inventory[slot]
        if (sentToBank) {
            for (slot in 0 until bank.capacity) player.bank[slot] = bank[slot]
        }
        player.attr[claimed] = true
        player.message(
            if (sentToBank) "You received your Warrior kit. Supplies that did not fit were sent to your bank."
            else "You received your Warrior kit.",
        )
        return true
    }
}
