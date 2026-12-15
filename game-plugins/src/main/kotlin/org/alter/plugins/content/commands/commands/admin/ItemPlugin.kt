package org.alter.plugins.content.commands.commands.admin

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.priv.Privilege
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.queue.TaskPriority
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.areas.draynor.PriestDraynorRewards
import java.text.DecimalFormat

class ItemPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        onCommand("draynorpriest", description = "Spawn the Priest quest reward set for testing") {
            if (!player.isPrivilegeEligible(Privilege.ADMIN_POWER) && !player.isPrivilegeEligible("item_spawn")) {
                player.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            val rewards = PriestDraynorRewards.all
            if (player.inventory.freeSlotCount < rewards.size) {
                player.message("You need ${rewards.size} free inventory slots for the full Priest set.")
                return@onCommand
            }
            rewards.forEach { (item, _) -> player.inventory.add(item) }
            player.message("The full Priest quest reward set has been added to your inventory.")
        }

        onCommand("darkset", description = "Spawn the full Armour of the Dark for testing") {
            val tester = player as? Client ?: return@onCommand
            if (!tester.loginUsername.equals("Turbo", ignoreCase = true) ||
                !tester.isPrivilegeEligible("item_spawn")
            ) {
                tester.message("This command is reserved for Turbo's testing account.")
                return@onCommand
            }
            val pieces = listOf("item.full_helm_of_the_dark", "item.protection_of_the_dark", "item.greaves_of_the_dark")
            if (tester.inventory.freeSlotCount < pieces.size) {
                tester.message("You need three free inventory slots for the full dark set.")
                return@onCommand
            }
            pieces.forEach { tester.inventory.add(it) }
            tester.message("The full Armour of the Dark has been added to your inventory.")
        }

        onCommand("item", description = "Spawn items") {
            if (!player.isPrivilegeEligible(Privilege.ADMIN_POWER) && !player.isPrivilegeEligible("item_spawn")) {
                player.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            val values = player.getCommandArgs()
            try {
                val item = values[0].toInt()
                val amount = if (values.size > 1) Math.min(Int.MAX_VALUE.toLong(), values[1].parseAmount()).toInt() else 1
                val exists = try {
                    getItem(item)
                    true
                } catch (_: IllegalStateException) {
                    false
                }
                if (exists) {
                    val def = getItem(Item(item).toUnnoted().id)
                    val result = player.inventory.add(item = item, amount = amount, assureFullInsertion = false)
                    player.message(
                        "You have spawned <col=801700>${DecimalFormat().format(result.completed)} x ${def.name}</col></col> ($item).",
                    )
                } else {
                    player.message("Item $item does not exist in cache.")
                }
            } catch (e: Exception) {
                player.queue(TaskPriority.STRONG) {
                    val item = spawn(player) ?: return@queue
                    if (item.amount > 0) {
                        player.message("You have spawned ${item.amount} x ${item.getName()}.")
                    } else {
                        player.message("You don't have enough inventory space.")
                    }
                }
            }
        }
    }

    suspend fun QueueTask.spawn(player: Player): Item? {
        val item = searchItemInput(player, "Select an item to spawn:")
        if (item == -1) {
            return null
        }
        val amount =
            when (options(player, "1", "5", "X", "Max", title = "How many would you like to spawn?")) {
                1 -> 1
                2 -> 5
                3 -> inputInt(player, "Enter amount to spawn")
                4 -> Int.MAX_VALUE
                else -> return null
            }
        val add = player.inventory.add(item, amount, assureFullInsertion = false)
        return Item(item, add.completed)
    }
}
