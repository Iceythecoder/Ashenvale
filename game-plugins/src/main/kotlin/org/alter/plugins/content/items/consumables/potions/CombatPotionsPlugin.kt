package org.alter.plugins.content.items.consumables.potions

import org.alter.api.Skills
import org.alter.api.ext.getInteractingSlot
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.entity.Player
import org.alter.game.model.item.Item
import org.alter.game.model.timer.POTION_DELAY
import org.alter.game.model.timer.TimerKey
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.rscm.RSCM.getRSCM

class CombatPotionsPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    private val meleeSkills = intArrayOf(Skills.ATTACK, Skills.STRENGTH, Skills.DEFENCE)
    private val boostDecay = TimerKey("super_combat_decay", tickOffline = false, resetOnDeath = true)

    init {
        bindDoses("super_combat_potion", "super combat potion", ::boostCombat)
        bindDoses("prayer_potion", "prayer potion", ::restorePrayer)
        onTimer(boostDecay) {
            val skills = player.getSkills()
            for (skill in meleeSkills) {
                val current = skills.getCurrentLevel(skill)
                if (current > skills.getBaseLevel(skill)) skills.setCurrentLevel(skill, current - 1)
            }
            if (meleeSkills.any { skills.getCurrentLevel(it) > skills.getBaseLevel(it) }) {
                player.timers[boostDecay] = 100
            }
        }
    }

    private fun bindDoses(key: String, name: String, effect: (Player) -> Unit) {
        val doses = listOf("item.vial") + (1..4).map { "item.$key$it" }
        for (dose in 1..4) {
            val itemId = getRSCM(doses[dose])
            val nextId = getRSCM(doses[dose - 1])
            // Revision 228 sends Drink as the first inventory item action (button option 2).
            onItemOption(doses[dose], option = 2) {
                if (player.isDead() || !player.lock.canItemInteract() || player.timers.has(POTION_DELAY)) return@onItemOption
                val slot = player.getInteractingSlot()
                if (slot !in 0 until player.inventory.capacity || player.inventory[slot]?.id != itemId) return@onItemOption

                player.inventory[slot] = Item(nextId)
                effect(player)
                player.animate(829)
                player.timers[POTION_DELAY] = 3
                player.message("You drink some of your $name.")
                val remaining = dose - 1
                player.message(when (remaining) {
                    0 -> "You have finished your potion."
                    1 -> "You have 1 dose of potion left."
                    else -> "You have $remaining doses of potion left."
                })
            }
        }
    }

    private fun boostCombat(player: Player) {
        val skills = player.getSkills()
        for (skill in meleeSkills) {
            val base = skills.getBaseLevel(skill)
            val boosted = base + 5 + base * 15 / 100
            skills.setCurrentLevel(skill, maxOf(skills.getCurrentLevel(skill), boosted))
        }
        if (!player.timers.has(boostDecay)) player.timers[boostDecay] = 100
    }

    private fun restorePrayer(player: Player) {
        val skills = player.getSkills()
        val base = skills.getBaseLevel(Skills.PRAYER)
        val restore = 7 + base / 4
        skills.incrementCurrentLevel(Skills.PRAYER, restore, capped = true)
    }
}
