package org.alter.plugins.content.commands.commands.admin

import dev.openrune.cache.CacheManager.getItem
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.priv.Privilege
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.queue.TaskPriority
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.areas.draynor.PriestDraynorRewards
import org.alter.plugins.content.combat.ArcaneSigil
import org.alter.plugins.content.combat.MageAreaAbilities
import org.alter.plugins.content.combat.PriestAreaAbilities
import org.alter.rscm.RSCM.getRSCM
import java.text.DecimalFormat

class ItemPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {
    private val paladinPieces = listOf(
        "item.faceguard_of_fortified_bleeding",
        "item.chestguard_of_fortified_bleeding",
        "item.legplates_of_fortified_bleeding",
        "item.bloodforge",
        "item.footplates_of_fortified_bleeding",
        "item.grandmace_of_fortified_bleeding",
        "item.cape_of_fortified_bleeding",
        "item.neckguard_of_fortified_bleeding",
    )
    private val paladinPieceIds = paladinPieces.map { getRSCM(it) }.toSet()

    init {
        onCommand("priestsigils", description = "Spawn the Priest ability sigils for testing") {
            val tester = player
            if (!tester.isPrivilegeEligible(Privilege.ADMIN_POWER) && !tester.isPrivilegeEligible("item_spawn")) {
                tester.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            if (!tester.isPriest) {
                tester.message("Choose the Priest class before using ::priestsigils.")
                return@onCommand
            }
            val missing = (PriestAreaAbilities.entries.map { it.item } + ArcaneSigil.PRIEST.item)
                .map { getRSCM(it) }.filterNot { tester.inventory.contains(it) || tester.bank.contains(it) }
            if (tester.inventory.freeSlotCount < missing.size) {
                tester.message("You need ${missing.size} free inventory slots for the missing Priest sigils.")
                return@onCommand
            }
            missing.forEach { tester.inventory.add(it) }
            tester.message("Added ${missing.size} missing Priest sigils.")
        }
        onCommand("magesigils", description = "Spawn the Mage sigil set for testing") {
            val tester = player as? Client ?: return@onCommand
            if (!tester.loginUsername.equals("Turbo3", ignoreCase = true) &&
                !tester.isPrivilegeEligible(Privilege.ADMIN_POWER) && !tester.isPrivilegeEligible("item_spawn")) {
                tester.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            if (tester.attr[STARTER_CLASS_ATTR] != "Mage") {
                tester.message("Choose the Mage class before using ::magesigils.")
                return@onCommand
            }
            val missing = (MageAreaAbilities.entries.map { it.item } + ArcaneSigil.MAGE.item)
                .map { getRSCM(it) }.filterNot { tester.inventory.contains(it) || tester.bank.contains(it) }
            if (tester.inventory.freeSlotCount < missing.size) {
                tester.message("You need ${missing.size} free inventory slots for the missing Mage sigils.")
                return@onCommand
            }
            missing.forEach { tester.inventory.add(it) }
            tester.message("Added ${missing.size} missing Mage sigils.")
        }
        paladinPieces.forEach { piece ->
            canEquipItem(piece) { player.canUsePaladinSet() }
        }
        onCommand("3rdwarrior", description = "Spawn Offensive Charge for Turbo") {
            val tester = player as? Client ?: return@onCommand
            if (!tester.loginUsername.equals("Turbo", ignoreCase = true) || !tester.isPrivilegeEligible("item_spawn")) {
                tester.message("This command is reserved for Turbo's testing account.")
                return@onCommand
            }
            if (tester.inventory.add("item.offensive_charge").completed == 1) {
                tester.message("Offensive Charge was added to your inventory.")
            } else {
                tester.message("You need a free inventory slot for Offensive Charge.")
            }
        }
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

        onCommand("manorpriest", description = "Prepare a Priest for Manor Survival testing") {
            val tester = player as? Client ?: return@onCommand
            if (!tester.isPrivilegeEligible(Privilege.ADMIN_POWER) && !tester.isPrivilegeEligible("item_spawn")) {
                tester.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            if (!tester.isPriest) {
                tester.message("Choose the Priest class before using ::manorpriest.")
                return@onCommand
            }
            if (!tester.isAlive() || tester.isLocked()) return@onCommand

            val rewards = (PriestDraynorRewards.all.map { it.first } + ArcaneSigil.PRIEST.item +
                PriestAreaAbilities.entries.map { it.item }).map { getRSCM(it) }
            val missing = rewards.filterNot {
                tester.inventory.contains(it) || tester.equipment.contains(it) || tester.bank.contains(it)
            }
            if (tester.inventory.freeSlotCount < missing.size) {
                tester.message("You need ${missing.size} free inventory slots for the missing Priest rewards.")
                return@onCommand
            }
            missing.forEach { tester.inventory.add(it) }
            val skills = tester.getSkills()
            for (skill in listOf(Skills.MAGIC, Skills.DEFENCE, Skills.HITPOINTS, Skills.PRAYER, Skills.SLAYER)) {
                val minimum = if (skill == Skills.SLAYER) 20 else 25
                if (skills.getBaseLevel(skill) < minimum) skills.setBaseLevel(skill, minimum)
            }
            tester.calculateAndSetCombatLevel()
            tester.attr[ArcaneSigil.priestTestAccess] = true
            PlayerSaving.savePlayer(tester)
            tester.message("Manor Priest ready. Added ${missing.size} missing items and set the Draynor testing level floors.")
        }

        onCommand("draynorpaladin", description = "Spawn the full Draynor Paladin set for testing") {
            if (!player.isPrivilegeEligible(Privilege.ADMIN_POWER) && !player.isPrivilegeEligible("item_spawn")) {
                player.message("You need item-spawn permission to use this command.")
                return@onCommand
            }
            if (!player.canUsePaladinSet()) return@onCommand
            if (player.inventory.freeSlotCount < paladinPieces.size) {
                player.message("You need ${paladinPieces.size} free inventory slots for the full Paladin set.")
                return@onCommand
            }
            paladinPieces.forEach { player.inventory.add(it) }
            player.message("The full Draynor Paladin set has been added to your inventory.")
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
                if (item in paladinPieceIds && !player.canUsePaladinSet()) return@onCommand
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

    private fun Player.canUsePaladinSet(): Boolean {
        if (attr[STARTER_CLASS_ATTR] == "Paladin" ||
            (this as? Client)?.loginUsername.equals("Turbo", ignoreCase = true)
        ) return true

        message("The Draynor Paladin set is reserved for Paladins.")
        return false
    }

    suspend fun QueueTask.spawn(player: Player): Item? {
        val item = searchItemInput(player, "Select an item to spawn:")
        if (item == -1) {
            return null
        }
        if (item in paladinPieceIds && !player.canUsePaladinSet()) return null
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
