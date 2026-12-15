package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.attr.STARTER_CLASS_ATTR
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
    init {
        onLogin {
            if (player.isWarrior && player.attr[CLAIMED] == true && player.attr[LEVEL_REWARD_GRANTED] != true) {
                grantLevelReward(player, includePrayer = false)
                save(player)
                player.message("Prove Your Worth rewards: level 5 Attack, Strength, and Defence.")
            }
            claimMissingPriestBook(player)
            InDireMeat.grantMissingArcaneRewards(player)
            ThosePeskyGoblins.grantPreviouslyCompletedRewards(player)
            refreshQuestInterface(player)
        }
        for (tutor in listOf(MELEE_QUEST_TUTOR, MAGIC_QUEST_TUTOR)) {
            onNpcOption(tutor, option = "Talk-to") {
                val character = player
                character.queue { talk(character, tutor) }
            }
        }
        onTimer(InDireMeat.trackerTimer) { InDireMeat.updateTracker(player) }
        onTimer(ThosePeskyGoblins.trackerTimer) { ThosePeskyGoblins.updateTracker(player) }
        ThosePeskyGoblins.goblins.forEach { goblin ->
            setCombatDef(goblin, ThosePeskyGoblins.combatAnimations(goblin))
            onNpcDeath(goblin) { ThosePeskyGoblins.onGoblinDeath(npc) }
        }
        onNpcDeath(FarmAnimalSpawnsPlugin.CHICKEN) {
            val killer = npc.attr[KILLER_ATTR]?.get() as? Client ?: return@onNpcDeath
            if (!FarmAnimalSpawnsPlugin.isChickenFarmSpawn(npc.spawnTile)) return@onNpcDeath
            if (!killer.hasLumbridgeQuestPath || killer.attr[CLAIMED] == true) return@onNpcDeath
            val progress = killer.attr[KILLS] ?: return@onNpcDeath
            if (progress >= REQUIRED_KILLS) return@onNpcDeath

            val updated = progress + 1
            killer.attr[KILLS] = updated
            PlayerSaving.savePlayer(killer)
            killer.message("Chickens slain: $updated/$REQUIRED_KILLS.")
            if (updated == REQUIRED_KILLS) {
                val tutorName = if (killer.isWarrior) "Melee Tutor" else "Magic Tutor"
                killer.message("Objective complete! Return to the $tutorName.")
            }
            refreshQuestInterface(killer)
        }
        onButton(COMPLETION_INTERFACE, 16) {
            if (player.interfaces.getModal() == COMPLETION_INTERFACE) player.closeInterface(COMPLETION_INTERFACE)
        }
    }

    private suspend fun QueueTask.talk(player: Player, tutor: String) {
        val tutorId = getRSCM(tutor)
        if (player.lumbridgeQuestTutor != tutor) {
            val message = when (player.lumbridgeQuestTutor) {
                MELEE_QUEST_TUTOR -> "The Melee Tutor has a challenge for you."
                MAGIC_QUEST_TUTOR -> "The Magic Tutor has a challenge for you."
                else -> "Speak to the Lumbridge Guide about choosing your path."
            }
            chatNpc(player, message, tutorId)
            return
        }
        if (player.attr[CLAIMED] == true) {
            claimMissingPriestBook(player)
            InDireMeat.talk(this, player)
            return
        }
        val progress = player.attr[KILLS]
        when {
            progress == null -> {
                val chosenClass = player.attr[STARTER_CLASS_ATTR]
                chatNpc(player, "So, you've chosen the path of the $chosenClass? Let's see if you've got what it takes.", tutorId)
                chatNpc(player, "There are some chickens near the goblins just up the road. Slay ten of them and return to me. Show me what you're worth!", tutorId)
                if (options(player, "I'll prove my worth!", "Maybe another time.", title = "Accept Prove Your Worth?") == 1 &&
                    player.lumbridgeQuestTutor == tutor && !player.attr.has(KILLS)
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
                val chosenClass = player.attr[STARTER_CLASS_ATTR]
                chatNpc(player, "Not bad, recruit! Every great $chosenClass starts somewhere, and you've just taken your first step.", tutorId)
                chatNpc(player, "I've got some equipment for you. You've earned it. Wear it with pride and keep getting stronger!", tutorId)
                claim(player)
            }
        }
    }

    private fun claim(player: Player) {
        if (!player.hasLumbridgeQuestPath || player.attr[CLAIMED] == true || (player.attr[KILLS] ?: 0) < REQUIRED_KILLS) return
        val priest = player.attr[STARTER_CLASS_ATTR] == "Priest"
        val rewards = when {
            player.isWarrior -> WARRIOR_REWARDS
            priest -> PRIEST_REWARDS + SHARED_CASTER_REWARDS
            else -> MAGE_REWARDS + SHARED_CASTER_REWARDS
        }
        if (player.inventory.freeSlotCount < rewards.size) {
            player.message("You need ${rewards.size} free inventory spaces to claim your rewards.")
            return
        }
        val itemIds = rewards.map { getRSCM(it.first) }
        itemIds.forEach { player.inventory.add(it) }
        player.attr[CLAIMED] = true
        if (priest) player.attr[PRIEST_BOOK_GRANTED] = true
        grantLevelReward(player, includePrayer = true)
        save(player)
        refreshQuestInterface(player)

        val rewardLines = if (player.isWarrior) {
            rewards.map { it.second } + listOf("Level 5 Attack and Strength", "Level 5 Defence", "Level 5 Prayer")
        } else if (priest) {
            listOf(
                "Blessed novice hood, robes and bottoms",
                "Blessed novice sandals and Blessed wraps",
                PRIEST_BOOK.second,
            ) + SHARED_CASTER_REWARDS.map { it.second } + "Level 5 Magic, Defence and Prayer"
        } else {
            listOf("Novice hat, robe top and robe bottom") + rewards.drop(3).map { it.second } + "Level 5 Magic, Defence and Prayer"
        }
        showCompletion(player, "Prove Your Worth!", rewardLines)
    }

    private fun claimMissingPriestBook(player: Player) {
        if (player.attr[STARTER_CLASS_ATTR] != "Priest" || player.attr[CLAIMED] != true ||
            player.attr[PRIEST_BOOK_GRANTED] == true
        ) return

        val item = getRSCM(PRIEST_BOOK.first)
        when {
            player.inventory.contains(item) || player.equipment.contains(item) || player.bank.contains(item) -> Unit
            player.inventory.add(item).completed == 1 -> player.message("You received the Blessed novice book for completing Prove Your Worth.")
            player.bank.add(item).completed == 1 -> player.message("Your Blessed novice book was sent to your bank.")
            else -> {
                player.message("Make room in your inventory or bank and speak to the Magic Tutor to claim your Blessed novice book.")
                return
            }
        }
        player.attr[PRIEST_BOOK_GRANTED] = true
        save(player)
    }

    companion object {
        private const val REQUIRED_KILLS = 10
        private const val COMPLETION_INTERFACE = 153
        private val KILLS = AttributeKey<Int>("prove_your_worth_kills")
        private val CLAIMED = AttributeKey<Boolean>("prove_your_worth_claimed")
        private val LEVEL_REWARD_GRANTED = AttributeKey<Boolean>("prove_your_worth_level_reward_granted")
        private val PRIEST_BOOK_GRANTED = AttributeKey<Boolean>("prove_your_worth_priest_book_granted")
        private val PRIEST_BOOK = "item.blessed_novice_book" to "Blessed novice book"
        private const val REWARD_LEVEL = 5
        private val WARRIOR_REWARDS = listOf(
            "item.squires_cloak" to "Squire's cloak",
            "item.amulet_of_growing_strength" to "Amulet of growing strength",
            "item.squires_stompers" to "Squire's stompers",
            "item.squires_gauntlets" to "Squire's gauntlets",
        )

        private val MAGE_REWARDS = listOf(
            "item.novice_hat" to "Novice hat",
            "item.novice_robe_top" to "Novice robe top",
            "item.novice_robe_bottom" to "Novice robe bottom",
            "item.novice_footwraps" to "Novice footwraps",
            "item.novice_gloves" to "Novice gloves",
        )
        private val PRIEST_REWARDS = listOf(
            "item.blessed_novice_hood" to "Blessed novice hood",
            "item.blessed_novice_robes" to "Blessed novice robes",
            "item.blessed_novice_bottoms" to "Blessed novice bottoms",
            "item.blessed_novice_sandals" to "Blessed novice sandals",
            "item.blessed_wraps" to "Blessed wraps",
            PRIEST_BOOK,
        )
        private val SHARED_CASTER_REWARDS = listOf(
            "item.amulet_of_novice_beginnings" to "Amulet of novice beginnings",
            "item.novice_cloak" to "Novice cloak",
            "item.novice_elemental_staff" to "Novice elemental staff",
        )

        fun resetProgress(player: Player) {
            player.attr.remove(KILLS)
            player.attr.remove(CLAIMED)
            player.attr.remove(LEVEL_REWARD_GRANTED)
            player.attr.remove(PRIEST_BOOK_GRANTED)
            InDireMeat.resetProgress(player)
            ThosePeskyGoblins.resetProgress(player)
            if (player.interfaces.getModal() == COMPLETION_INTERFACE) player.closeInterface(COMPLETION_INTERFACE)
            refreshQuestInterface(player)
        }

        fun showCompletion(player: Player, title: String, rewardLines: List<String>) {
            player.openInterface(COMPLETION_INTERFACE, InterfaceDestination.MAIN_SCREEN)
            player.setComponentText(COMPLETION_INTERFACE, 4, "You have completed $title")
            player.setComponentHidden(COMPLETION_INTERFACE, 6, true)
            player.setComponentText(COMPLETION_INTERFACE, 8, if (rewardLines.isEmpty()) "" else "Rewards:")
            for (line in 0..6) {
                player.setComponentText(COMPLETION_INTERFACE, 9 + line, rewardLines.getOrNull(line).orEmpty())
            }
            player.setInterfaceEvents(COMPLETION_INTERFACE, 16, -1..-1, InterfaceEvent.ClickOp1)
        }

        private fun grantLevelReward(player: Player, includePrayer: Boolean) {
            val skills = player.getSkills()
            val classSkills = if (player.isWarrior) listOf(Skills.ATTACK, Skills.STRENGTH) else listOf(Skills.MAGIC)
            val coreSkills = classSkills + Skills.DEFENCE
            val rewardSkills = if (includePrayer) coreSkills + Skills.PRAYER else coreSkills
            for (skill in rewardSkills) {
                if (skills.getBaseLevel(skill) < REWARD_LEVEL) {
                    skills.setBaseLevel(skill, REWARD_LEVEL)
                }
            }
            player.calculateAndSetCombatLevel()
            player.attr[LEVEL_REWARD_GRANTED] = true
        }

        fun refreshQuestInterface(player: Player) {
            if (player.hasLumbridgeQuestPath && player.attr[CLAIMED] == true) {
                InDireMeat.refreshInterface(player)
                return
            }
            val kills = player.attr[KILLS]
            val eligible = player.hasLumbridgeQuestPath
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
            QuestIndicator.update(player, player.lumbridgeQuestTutorId(), status)
        }

        private fun save(player: Player) {
            if (player is Client) PlayerSaving.savePlayer(player)
        }
    }
}
