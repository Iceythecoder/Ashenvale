package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.areas.lumbridge.spawns.FarmAnimalSpawnsPlugin
import org.alter.plugins.content.interfaces.quest.ObjectiveTracker
import org.alter.plugins.content.interfaces.quest.QuestIndicator
import org.alter.rscm.RSCM.getRSCM

class ProveYourWorthPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    private val tutorId = getRSCM(TUTOR)

    init {
        onLogin {
            if (player.isWarrior && player.attr[CLAIMED] == true && player.attr[LEVEL_REWARD_GRANTED] != true) {
                grantLevelReward(player, includePrayer = false)
                save(player)
                player.message("Prove Your Worth rewards: level 5 Attack, Strength, and Defence.")
            }
            refreshQuestInterface(player)
        }
        onNpcOption(TUTOR, option = "Talk-to") {
            val character = player
            character.queue { talk(character) }
        }
        onTimer(InDireMeat.trackerTimer) { InDireMeat.updateTracker(player) }
        onNpcDeath(FarmAnimalSpawnsPlugin.CHICKEN) {
            val killer = npc.attr[KILLER_ATTR]?.get() as? Client ?: return@onNpcDeath
            if (!FarmAnimalSpawnsPlugin.isChickenFarmSpawn(npc.spawnTile)) return@onNpcDeath
            if (!killer.isWarrior || killer.attr[CLAIMED] == true) return@onNpcDeath
            val progress = killer.attr[KILLS] ?: return@onNpcDeath
            if (progress >= REQUIRED_KILLS) return@onNpcDeath

            val updated = progress + 1
            killer.attr[KILLS] = updated
            PlayerSaving.savePlayer(killer)
            killer.message("Chickens slain: $updated/$REQUIRED_KILLS.")
            if (updated == REQUIRED_KILLS) {
                killer.message("Objective complete! Return to the Melee Tutor.")
            }
            refreshQuestInterface(killer)
        }
        onButton(COMPLETION_INTERFACE, 16) {
            if (player.interfaces.getModal() == COMPLETION_INTERFACE) player.closeInterface(COMPLETION_INTERFACE)
        }
    }

    private suspend fun QueueTask.talk(player: Player) {
        if (!player.isWarrior) {
            chatNpc(player, "This challenge is for Warriors.", tutorId)
            return
        }
        if (player.attr[CLAIMED] == true) {
            InDireMeat.talk(this, player)
            return
        }
        val progress = player.attr[KILLS]
        when {
            progress == null -> {
                chatNpc(player, "So, you've chosen the path of the Warrior? Let's see if you've got what it takes.", tutorId)
                chatNpc(player, "There are some chickens near the goblins just up the road. Slay ten of them and return to me. Show me what you're worth!", tutorId)
                if (options(player, "I'll prove my worth!", "Maybe another time.", title = "Accept Prove Your Worth?") == 1 &&
                    player.isWarrior && !player.attr.has(KILLS)
                ) {
                    player.attr[KILLS] = 0
                    save(player)
                    refreshQuestInterface(player)
                    player.message("Quest started: Prove Your Worth.")
                    player.message("Objective: Kill 10 chickens.")
                }
            }
            progress < REQUIRED_KILLS -> {
                chatNpc(player, "Back already? You've slain $progress/10 chickens. Finish the job and then we'll talk.", tutorId)
            }
            else -> {
                chatNpc(player, "Not bad, recruit! Every great Warrior starts somewhere, and you've just taken your first step.", tutorId)
                chatNpc(player, "I've got some equipment for you. You've earned it. Wear it with pride and keep getting stronger!", tutorId)
                claim(player)
            }
        }
    }

    private fun claim(player: Player) {
        if (!player.isWarrior || player.attr[CLAIMED] == true || (player.attr[KILLS] ?: 0) < REQUIRED_KILLS) return
        if (player.inventory.freeSlotCount < REWARDS.size) {
            player.message("You need four free inventory spaces to claim your rewards.")
            return
        }
        val itemIds = REWARDS.map { getRSCM(it.first) }
        itemIds.forEach { player.inventory.add(it) }
        player.attr[CLAIMED] = true
        grantLevelReward(player, includePrayer = true)
        save(player)
        refreshQuestInterface(player)

        val rewardLines = REWARDS.map { it.second } + listOf("Level 5 Attack and Strength", "Level 5 Defence", "Level 5 Prayer")
        showCompletion(player, "Prove Your Worth!", rewardLines)
    }

    companion object {
        private const val TUTOR = "npc.melee_combat_tutor"
        private const val REQUIRED_KILLS = 10
        private const val COMPLETION_INTERFACE = 153
        private val KILLS = AttributeKey<Int>("prove_your_worth_kills")
        private val CLAIMED = AttributeKey<Boolean>("prove_your_worth_claimed")
        private val LEVEL_REWARD_GRANTED = AttributeKey<Boolean>("prove_your_worth_level_reward_granted")
        private const val REWARD_LEVEL = 5
        private val REWARDS = listOf(
            "item.squires_cloak" to "Squire's cloak",
            "item.amulet_of_growing_strength" to "Amulet of growing strength",
            "item.squires_stompers" to "Squire's stompers",
            "item.squires_gauntlets" to "Squire's gauntlets",
        )

        fun resetProgress(player: Player) {
            player.attr.remove(KILLS)
            player.attr.remove(CLAIMED)
            player.attr.remove(LEVEL_REWARD_GRANTED)
            InDireMeat.resetProgress(player)
            if (player.interfaces.getModal() == COMPLETION_INTERFACE) player.closeInterface(COMPLETION_INTERFACE)
            refreshQuestInterface(player)
        }

        fun showCompletion(player: Player, title: String, rewardLines: List<String>) {
            player.openInterface(COMPLETION_INTERFACE, InterfaceDestination.MAIN_SCREEN)
            player.setComponentText(COMPLETION_INTERFACE, 4, "You have completed $title")
            player.setComponentHidden(COMPLETION_INTERFACE, 6, true)
            player.setComponentText(COMPLETION_INTERFACE, 8, "Rewards:")
            for (line in 0..6) {
                player.setComponentText(COMPLETION_INTERFACE, 9 + line, rewardLines.getOrNull(line).orEmpty())
            }
            player.setInterfaceEvents(COMPLETION_INTERFACE, 16, -1..-1, InterfaceEvent.ClickOp1)
        }

        private fun grantLevelReward(player: Player, includePrayer: Boolean) {
            val skills = player.getSkills()
            val meleeSkills = listOf(Skills.ATTACK, Skills.STRENGTH, Skills.DEFENCE)
            val rewardSkills = if (includePrayer) meleeSkills + Skills.PRAYER else meleeSkills
            for (skill in rewardSkills) {
                if (skills.getBaseLevel(skill) < REWARD_LEVEL) {
                    skills.setBaseLevel(skill, REWARD_LEVEL)
                }
            }
            player.calculateAndSetCombatLevel()
            player.attr[LEVEL_REWARD_GRANTED] = true
        }

        fun refreshQuestInterface(player: Player) {
            if (player.isWarrior && player.attr[CLAIMED] == true) {
                InDireMeat.refreshInterface(player)
                return
            }
            val kills = player.attr[KILLS]
            val eligible = player.isWarrior
            if (eligible && kills != null) {
                ObjectiveTracker.show(player, ObjectiveTracker.Kind.KILLS, getRSCM(FarmAnimalSpawnsPlugin.CHICKEN), kills, REQUIRED_KILLS)
            } else {
                ObjectiveTracker.hide(player)
            }
            val status = when {
                !eligible -> QuestIndicator.Status.HIDDEN
                kills == null -> QuestIndicator.Status.AVAILABLE
                kills >= REQUIRED_KILLS -> QuestIndicator.Status.READY
                else -> QuestIndicator.Status.HIDDEN
            }
            QuestIndicator.update(player, getRSCM(TUTOR), status)
        }

        private fun save(player: Player) {
            if (player is Client) PlayerSaving.savePlayer(player)
        }
    }
}
