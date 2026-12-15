package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.ext.chatNpc
import org.alter.api.ext.calculateAndSetCombatLevel
import org.alter.api.ext.interfaceOptions
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.api.ext.resetSkillLevels
import org.alter.api.ext.sendCombatLevelText
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.attr.STARTER_CLASS_PENDING_ATTR
import org.alter.game.model.combat.Warrior
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.TaskPriority
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.interfaces.gameframe.tabs.skills.refreshClassSkillsTab
import org.alter.rscm.RSCM.getRSCM

class LumbridgeGuidePlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    private val guideId = getRSCM("npc.lumbridge_guide")

    init {
        onLogin {
            val character = player
            if (WarriorStarterKit.grant(character) && character is Client) PlayerSaving.savePlayer(character)
            if (player.attr[STARTER_CLASS_PENDING_ATTR] == true) {
                introduceClasses(player)
            }
        }

        onNpcOption("npc.lumbridge_guide", option = "Talk-to") {
            val character = player
            if (WarriorStarterKit.grant(character) && character is Client) PlayerSaving.savePlayer(character)
            introduceClasses(character)
        }

        onCommand("resetclass", description = "Reset your class, skill levels, experience, and quests") {
            val character = player
            character.attr.remove(STARTER_CLASS_ATTR)
            character.attr[STARTER_CLASS_PENDING_ATTR] = true
            character.resetSkillLevels()
            character.calculateAndSetCombatLevel()
            character.refreshClassSkillsTab()
            ProveYourWorthPlugin.resetProgress(character)
            if (character is Client) PlayerSaving.savePlayer(character)
            character.message("Your class, skill levels, experience, and quests have been reset.")
            introduceClasses(character)
        }
    }

    private fun introduceClasses(player: Player) {
        if (player.attr.has(STARTER_CLASS_ATTR)) return

        player.queue(TaskPriority.STRONG) {
            for (paragraph in INTRODUCTION) {
                chatNpc(player, paragraph, npc = guideId, title = "Lumbridge Guide")
            }

            val index = interfaceOptions(player, *CLASSES, title = "Choose your class")
            val chosenClass = CLASSES.getOrNull(index) ?: return@queue
            player.attr[STARTER_CLASS_ATTR] = chosenClass
            player.attr.remove(STARTER_CLASS_PENDING_ATTR)
            ProveYourWorthPlugin.refreshQuestInterface(player)
            if (player.isWarrior) {
                player.sendCombatLevelText()
                player.refreshClassSkillsTab()
                WarriorStarterKit.grant(player)
            }
            if (player is Client) PlayerSaving.savePlayer(player)
            player.message("You chose the $chosenClass class.")
        }
    }

    private companion object {
        val CLASSES = arrayOf(Warrior.CLASS_NAME, "Paladin", "Hunter", "Rogue", "Priest", "Shaman", "Mage", "Warlock", "Druid")
        val INTRODUCTION = listOf(
            "Greetings, adventurer! Welcome to Lumbridge. Every great hero begins their journey somewhere, and yours begins right here.",
            "Before you venture beyond these castle walls, you must decide what kind of adventurer you wish to become.",
            "There are nine paths you may follow. Each offers unique abilities, powerful equipment and its own way of overcoming the dangers of Gielinor.",
            "As you grow stronger, you will unlock new abilities and equipment. Your choice will shape how you fight, but how you master your class is entirely up to you.",
        )
    }
}
