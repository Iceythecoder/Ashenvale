package org.alter.plugins.content.areas.draynor

import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.cfg.Animation
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.areas.lumbridge.npcs.ProveYourWorthPlugin
import org.alter.plugins.content.areas.lumbridge.spawns.WizardsTowerVampyresPlugin
import org.alter.plugins.content.interfaces.quest.ObjectiveTracker
import org.alter.rscm.RSCM.getRSCM

class ShadowsOverDraynorPlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    private val oldMan = getRSCM(QUEST_GIVER)
    private val feral = getRSCM(WizardsTowerVampyresPlugin.FERAL)
    private val juvenile = getRSCM(WizardsTowerVampyresPlugin.JUVENILE)

    init {
        onNpcOption(QUEST_GIVER, "Talk-to") {
            val character = player
            character.queue { talk(character) }
        }
        onNpcDeath(WizardsTowerVampyresPlugin.FERAL) { recordKill(npc, feralKills, REQUIRED_FERAL) }
        onNpcDeath(WizardsTowerVampyresPlugin.JUVENILE) { recordKill(npc, juvenileKills, REQUIRED_JUVENILE) }
        onNpcDeath("npc.vyrewatch_scout") { TheyAreNear.recordKill(npc) }
        onNpcDeath("npc.vyrewatch_rampager") { TheyAreNear.recordKill(npc) }
        onNpcDeath("npc.vampyre_tank") { TheBigOnesNeedLoveToo.recordKill(npc) }
        onLogin {
            refreshTracker(player)
            TheyAreNear.refreshTracker(player)
            TheBigOnesNeedLoveToo.refreshTracker(player)
            grantRewards(player)
        }
        onCommand("shadowsjournal", description = "Read the Shadows over Draynor quest journal") { openJournal(player) }
        onButton(JOURNAL, 7) {
            if (player.interfaces.getModal() == JOURNAL) player.closeInterface(JOURNAL)
        }
    }

    private suspend fun QueueTask.talk(player: Player) {
        when (player.attr[stage]) {
            Stage.COMPLETE -> {
                grantRewards(player)
                if (player.attr[completionShown] != true) {
                    chatNpc(player, "My friends are safe, thanks to you. You have my gratitude.", oldMan)
                    showCompletion(player)
                } else if (player.isWarrior || player.isPriest) {
                    TheyAreNear.talk(this, player, oldMan)
                } else {
                    chatNpc(player, "My friends are safe, thanks to you. You have my gratitude.", oldMan)
                }
            }
            Stage.ACTIVE -> {
                if (ready(player)) {
                    chatNpc(player, "You dealt with the vampyres? Thank goodness. My acquaintances made it back to safety.", oldMan)
                    chatPlayer(player, "I'm glad they made it out.")
                    chatNpc(player, "As am I. Thank you, adventurer. Draynor owes you a debt.", oldMan)
                    if (player.attr[stage] != Stage.ACTIVE || !ready(player)) return
                    player.attr[stage] = Stage.COMPLETE
                    grantRewards(player)
                    ObjectiveTracker.clearPriority(player)
                    ProveYourWorthPlugin.refreshQuestInterface(player)
                    player.message("Quest complete: $TITLE.")
                    showCompletion(player)
                } else {
                    chatNpc(player, "Please hurry. My friends are still in danger across the bridge.", oldMan, Animation.CHAT_WORRIED3)
                    chatNpc(player, "You've slain ${player.attr[feralKills] ?: 0}/$REQUIRED_FERAL feral vampyres and ${player.attr[juvenileKills] ?: 0}/$REQUIRED_JUVENILE juveniles.", oldMan)
                }
            }
            else -> introduce(player)
        }
    }

    private suspend fun QueueTask.introduce(player: Player) {
        chatNpc(player, "Ah, adventurer! A moment of your time, if you would. Something rather troubling has come to my attention.", oldMan, Animation.CHAT_WORRIED2)
        chatPlayer(player, "Is something wrong?")
        chatNpc(player, "I'm afraid so. A few of my wizard acquaintances have found themselves in a rather unfortunate predicament, just across the bridge, not far from here.", oldMan, Animation.CHAT_WORRIED3)
        chatPlayer(player, "What sort of predicament?")
        chatNpc(player, "Vampyres, adventurer. Rampant, bloodthirsty creatures. They've taken several of my acquaintances hostage, and I fear they have little intention of letting them go.", oldMan, Animation.CHAT_WORRIED3)
        chatPlayer(player, "Vampyres? Where did they come from?")
        chatNpc(player, "That is precisely what worries me. These creatures appear to have broken free from somewhere. Something must have happened... something I had hoped would remain undisturbed.", oldMan, Animation.CHAT_WORRIED4)
        chatPlayer(player, "What do you mean by that?")
        chatNpc(player, "Nothing you need concern yourself with just yet. There are more pressing matters at hand, and I'd rather not speculate until I know more.", oldMan, Animation.CHAT_SUSPICIOUS2)
        chatPlayer(player, "Can't you deal with them yourself?")
        chatNpc(player, "Under ordinary circumstances, perhaps. But there are matters here in Draynor that require my immediate attention. I cannot afford to leave them unattended. Not now.", oldMan, Animation.CHAT_WORRIED2)
        chatNpc(player, "Please, adventurer. Find my acquaintances and see that they are brought to safety. I fear we may already be running out of time.", oldMan, Animation.CHAT_WORRIED3)

        while (true) {
            when (options(player, ACCEPT, MORE, DECLINE, title = TITLE)) {
                1 -> {
                    chatPlayer(player, ACCEPT)
                    chatNpc(player, "Thank goodness. Follow the road out of the village and cross the nearby bridge. You should find them somewhere beyond it.", oldMan)
                    chatNpc(player, "And adventurer... should you discover anything unusual about these creatures, come straight back to me.", oldMan, Animation.CHAT_WORRIED2)
                    chatPlayer(player, "Anything unusual?")
                    chatNpc(player, "You'll know. At least, I sincerely hope you will.", oldMan, Animation.CHAT_WORRIED3)
                    if (player.attr.has(stage)) return
                    player.attr[stage] = Stage.ACTIVE
                    save(player)
                    refreshTracker(player)
                    player.message("Quest started: $TITLE. Read your journal with ::shadowsjournal.")
                    return
                }
                2 -> {
                    chatPlayer(player, MORE)
                    chatNpc(player, "Vampyres seldom act without purpose. For so many of them to appear at once, so close to Draynor... No, it cannot be a coincidence.", oldMan, Animation.CHAT_WORRIED3)
                    chatPlayer(player, "You sound like you know something.")
                    chatNpc(player, "I have my suspicions, but I pray that I am mistaken.", oldMan, Animation.CHAT_SUSPICIOUS2)
                }
                3 -> {
                    chatPlayer(player, DECLINE)
                    chatNpc(player, "I understand. Though I do hope you reconsider. I dread to think what might become of them if nobody intervenes.", oldMan, Animation.CHAT_WORRIED3)
                    return
                }
                else -> return
            }
        }
    }

    private fun recordKill(npc: Npc, key: AttributeKey<Int>, required: Int) {
        if (!WizardsTowerVampyresPlugin.isTowerSpawn(npc)) return
        val killer = npc.attr[KILLER_ATTR]?.get() as? Client ?: return
        if (killer.attr[stage] != Stage.ACTIVE) return
        val count = killer.attr[key] ?: 0
        if (count >= required) return
        killer.attr[key] = count + 1
        save(killer)
        refreshTracker(killer)
        if (ready(killer)) killer.message("Objective complete! Return to the Wise Old Man in Draynor Village.")
    }

    private fun refreshTracker(player: Player) {
        if (player.attr[stage] != Stage.ACTIVE) return
        ObjectiveTracker.showPair(
            player,
            ObjectiveTracker.Objective(ObjectiveTracker.Kind.KILLS, feral, player.attr[feralKills] ?: 0, REQUIRED_FERAL),
            ObjectiveTracker.Objective(ObjectiveTracker.Kind.KILLS, juvenile, player.attr[juvenileKills] ?: 0, REQUIRED_JUVENILE),
            priority = true,
        )
    }

    private fun openJournal(player: Player) {
        val progress = player.attr[stage]
        val lines = if (progress == null) {
            listOf("I can start this quest by speaking to the Wise Old Man in Draynor Village.")
        } else {
            listOf(
                "The Wise Old Man in Draynor Village is concerned about a group of his",
                "wizard acquaintances who have been taken hostage by rampant vampyres.",
                "",
                "He has asked me to cross the nearby bridge, locate the captured",
                "wizards and bring them to safety.",
                "",
                "The Wise Old Man seems to know more about the sudden appearance",
                "of these vampyres than he is willing to reveal.",
                "",
            ) + when {
                progress == Stage.COMPLETE -> listOf("I reported back to the Wise Old Man. The wizards are safe.", "<col=008000>Quest complete.</col>")
                ready(player) -> listOf("I defeated the vampyres. I should return to the Wise Old Man.")
                else -> listOf(
                    "Current objective: defeat the vampyres at Wizards' Tower.",
                    "Feral vampyres slain: ${player.attr[feralKills] ?: 0}/$REQUIRED_FERAL",
                    "Juvenile vampyres slain: ${player.attr[juvenileKills] ?: 0}/$REQUIRED_JUVENILE",
                )
            }
        }
        player.openInterface(JOURNAL, InterfaceDestination.MAIN_SCREEN)
        player.setComponentText(JOURNAL, 4, TITLE)
        player.setComponentHidden(JOURNAL, 8, true)
        player.setComponentHidden(JOURNAL, 9, true)
        for ((index, line) in lines.withIndex()) player.setComponentText(JOURNAL, 10 + index, line)
        player.setInterfaceEvents(JOURNAL, 7, -1..-1, InterfaceEvent.ClickOp1)
    }

    private fun ready(player: Player): Boolean =
        (player.attr[feralKills] ?: 0) >= REQUIRED_FERAL && (player.attr[juvenileKills] ?: 0) >= REQUIRED_JUVENILE

    private fun grantRewards(player: Player) {
        val armourRewards = armourRewardsFor(player)
        if (player.attr[stage] != Stage.COMPLETE || armourRewards.all { player.attr[it.granted] == true }) return
        val skills = player.getSkills()
        val increased = mutableListOf<Int>()
        for (skill in rewardSkills.filter(player::canTrainSkill)) {
            if (skills.getBaseLevel(skill) < REWARD_LEVEL) {
                skills.setBaseLevel(skill, REWARD_LEVEL)
                increased.add(skill)
            }
        }
        if (increased.isNotEmpty()) player.calculateAndSetCombatLevel()
        for (piece in armourRewards) {
            if (player.attr[piece.granted] == true) continue
            val item = getRSCM(piece.item)
            val delivery = when {
                player.inventory.add(item).completed == 1 -> "inventory"
                player.bank.add(item).completed == 1 -> "bank"
                else -> break
            }
            player.attr[piece.granted] = true
            player.message("${piece.name} was added to your $delivery.")
        }
        save(player)
        if (increased.isNotEmpty()) player.message("Quest rewards raised these skills to level 15: ${increased.joinToString { Skills.getSkillName(player.world, it) }}.")
        if (armourRewards.any { player.attr[it.granted] != true }) {
            player.message("Make room in your inventory or bank, then speak to the Wise Old Man to claim your remaining armour.")
        }
    }

    private data class ArmourReward(val item: String, val name: String, val granted: AttributeKey<Boolean>)

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }

    private fun showCompletion(player: Player) {
        if (player.attr[stage] != Stage.COMPLETE || player.attr[completionShown] == true) return
        ProveYourWorthPlugin.showCompletion(
            player,
            TITLE,
            listOf(
                if (player.canTrainSkill(Skills.ATTACK)) "Level 15 Attack, Strength and Defence" else "Level 15 Defence",
                "Level 15 Hitpoints and Prayer",
            ) + armourRewardsFor(player).map { it.name },
        )
        player.attr[completionShown] = true
        save(player)
    }

    companion object {
        private const val QUEST_GIVER = "npc.wise_old_man"
        private const val TITLE = "Shadows over Draynor"
        private const val JOURNAL = 119
        private const val REQUIRED_FERAL = 5
        private const val REQUIRED_JUVENILE = 10
        private const val REWARD_LEVEL = 15
        private val rewardSkills = intArrayOf(Skills.DEFENCE, Skills.STRENGTH, Skills.ATTACK, Skills.HITPOINTS, Skills.PRAYER)
        private const val ACCEPT = "I'll see what I can do."
        private const val MORE = "Is there anything else I should know?"
        private const val DECLINE = "I've got other matters to attend to."

        private val stage = AttributeKey<Int>("shadows_over_draynor_stage")
        private val feralKills = AttributeKey<Int>("shadows_over_draynor_feral_kills")
        private val juvenileKills = AttributeKey<Int>("shadows_over_draynor_juvenile_kills")
        private val armourRewards = listOf(
            ArmourReward("item.full_helm_of_the_dark", "Full helm of the Dark", AttributeKey("shadows_over_draynor_helm_granted")),
            ArmourReward("item.protection_of_the_dark", "Protection of the Dark", AttributeKey("shadows_over_draynor_body_granted")),
            ArmourReward("item.greaves_of_the_dark", "Greaves of the Dark", AttributeKey("shadows_over_draynor_greaves_granted")),
        )
        private val priestArmourRewards = PriestDraynorRewards.robes.map { (item, name) ->
            ArmourReward(item, name, AttributeKey("shadows_over_draynor_granted_${item.removePrefix("item.")}"))
        }

        private val hunterArmourRewards = listOf("helm", "chestplate", "tassets", "boots", "vambraces").map { piece ->
            ArmourReward("item.crimson_eclipse_$piece", "Crimson Eclipse $piece",
                AttributeKey("shadows_over_draynor_granted_crimson_eclipse_$piece"))
        }

        private fun armourRewardsFor(player: Player) = when {
            player.attr[STARTER_CLASS_ATTR] == "Hunter" -> hunterArmourRewards
            player.isPriest -> priestArmourRewards
            else -> armourRewards
        }
        private val completionShown = AttributeKey<Boolean>("shadows_over_draynor_completion_shown")

        fun isComplete(player: Player): Boolean = player.attr[stage] == Stage.COMPLETE

        fun resetProgress(player: Player) {
            TheBigOnesNeedLoveToo.reset(player)
            TheyAreNear.reset(player)
            if (player.attr[stage] == Stage.ACTIVE) ObjectiveTracker.clearPriority(player)
            player.attr.remove(stage)
            player.attr.remove(feralKills)
            player.attr.remove(juvenileKills)
            (armourRewards + priestArmourRewards + hunterArmourRewards).forEach { player.attr.remove(it.granted) }
            player.attr.remove(completionShown)
            if (player.interfaces.getModal() == JOURNAL) player.closeInterface(JOURNAL)
        }
    }

    private object Stage {
        const val ACTIVE = 1
        const val COMPLETE = 2
    }
}
