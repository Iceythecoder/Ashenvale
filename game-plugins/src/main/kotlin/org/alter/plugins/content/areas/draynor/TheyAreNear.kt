package org.alter.plugins.content.areas.draynor

import dev.openrune.cache.tools.DraynorVyrewatchPacking
import org.alter.api.Skills
import org.alter.api.ext.calculateAndSetCombatLevel
import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.areas.lumbridge.npcs.ProveYourWorthPlugin
import org.alter.plugins.content.interfaces.quest.ObjectiveTracker
import org.alter.rscm.RSCM.getRSCM

internal object TheyAreNear {
    private const val TITLE = "They are near"
    private const val SCOUTS_REQUIRED = 5
    private const val RAMPAGERS_REQUIRED = 7
    private val scouts = AttributeKey<Int>("they_are_near_scout_kills")
    private val rampagers = AttributeKey<Int>("they_are_near_rampager_kills")
    private val completed = AttributeKey<Boolean>("they_are_near_completed")
    private val rewards = listOf(
        "item.deflector_of_the_flowing_blood" to "Deflector of the flowing blood",
        "item.warstompers_of_the_flowing_blood" to "Warstompers of the flowing blood",
    )

    suspend fun talk(dialog: QueueTask, player: Player, oldMan: Int) = with(dialog) {
        when {
            isComplete(player) -> TheBigOnesNeedLoveToo.talk(this, player, oldMan)
            !player.attr.has(scouts) -> {
                chatNpc(player, "Ah, adventurer! I'm afraid we've got another rather troublesome situation on our hands.", oldMan)
                chatNpc(player, "More vampyres have been spotted lurking around the village. Five of them appear to be scouts, hiding amongst the tree lines, no doubt observing our defences.", oldMan)
                chatNpc(player, "The other seven are considerably less subtle. They've been rampaging through the farmers' fields, threatening our precious dough supply!", oldMan)
                chatPlayer(player, "Our dough supply?")
                chatNpc(player, "Precisely! A village without bread is a miserable village indeed. And I, for one, refuse to face a vampyre invasion on an empty stomach.", oldMan)
                chatNpc(player, "I need you to hunt down the five scouts hiding amongst the trees and put an end to the seven rampagers terrorising the fields.", oldMan)
                chatPlayer(player, "I'll take care of them.")
                chatNpc(player, "Splendid! Do be careful, though. The scouts may be difficult to spot, and the rampagers aren't particularly fond of visitors.", oldMan)
                chatNpc(player, "Return to me once all twelve have been dealt with. The farmers, and indeed my breakfast, are counting on you!", oldMan)
                if (!eligible(player) || player.attr.has(scouts)) return@with
                player.attr[scouts] = 0
                player.attr[rampagers] = 0
                save(player)
                refreshTracker(player)
                player.message("Quest started: $TITLE.")
            }
            !ready(player) -> chatNpc(
                player,
                "You've dealt with ${player.attr[scouts]}/$SCOUTS_REQUIRED scouts and ${player.attr[rampagers]}/$RAMPAGERS_REQUIRED rampagers. Keep at it, adventurer.",
                oldMan,
            )
            else -> {
                chatNpc(player, "You've dealt with both groups? Splendid. The village can rest easier, and I can finally have my breakfast.", oldMan)
                complete(player)
            }
        }
    }

    fun recordKill(npc: Npc) {
        val killer = npc.attr[KILLER_ATTR]?.get() as? Client ?: return
        if (!eligible(killer) || !killer.attr.has(scouts) || killer.attr[completed] == true) return
        val (key, required) = when (npc.id) {
            DraynorVyrewatchPacking.SCOUT -> scouts to SCOUTS_REQUIRED
            DraynorVyrewatchPacking.RAMPAGER -> rampagers to RAMPAGERS_REQUIRED
            else -> return
        }
        val count = killer.attr[key] ?: 0
        if (count >= required) return
        killer.attr[key] = count + 1
        save(killer)
        refreshTracker(killer)
        if (ready(killer)) killer.message("Objective complete! Return to the Wise Old Man.")
    }

    fun refreshTracker(player: Player) {
        if (!eligible(player) || !player.attr.has(scouts) || player.attr[completed] == true) return
        ObjectiveTracker.showPair(
            player,
            ObjectiveTracker.Objective(ObjectiveTracker.Kind.KILLS, DraynorVyrewatchPacking.SCOUT, player.attr[scouts] ?: 0, SCOUTS_REQUIRED),
            ObjectiveTracker.Objective(ObjectiveTracker.Kind.KILLS, DraynorVyrewatchPacking.RAMPAGER, player.attr[rampagers] ?: 0, RAMPAGERS_REQUIRED),
            priority = true,
        )
    }

    fun isComplete(player: Player): Boolean = player.attr[completed] == true

    fun reset(player: Player) {
        if (player.attr.has(scouts) && player.attr[completed] != true) ObjectiveTracker.clearPriority(player)
        player.attr.remove(scouts)
        player.attr.remove(rampagers)
        player.attr.remove(completed)
    }

    private fun complete(player: Player) {
        if (!eligible(player) || !ready(player) || player.attr[completed] == true) return
        val rewards = if (player.isPriest) PriestDraynorRewards.wrapsAndSandals else rewards
        if (player.inventory.freeSlotCount + player.bank.freeSlotCount < rewards.size) {
            player.message("Free up two spaces in your inventory or bank and speak to the Wise Old Man again.")
            return
        }
        for ((key, name) in rewards) {
            val item = getRSCM(key)
            if (player.inventory.freeSlotCount > 0) {
                player.inventory.add(item)
            } else {
                player.bank.add(item)
                player.message("$name was sent to your bank.")
            }
        }

        if (player.isWarrior) {
            val skills = player.getSkills()
            for (skill in listOf(Skills.ATTACK, Skills.STRENGTH, Skills.DEFENCE, Skills.HITPOINTS, Skills.PRAYER, Skills.SLAYER)) {
                val level = if (skill == Skills.SLAYER) 10 else 20
                if (skills.getBaseLevel(skill) < level) skills.setBaseLevel(skill, level)
            }
            player.calculateAndSetCombatLevel()
        }
        player.attr[completed] = true
        save(player)
        ObjectiveTracker.clearPriority(player)
        ProveYourWorthPlugin.refreshQuestInterface(player)
        player.message("Quest complete: $TITLE.")
        ProveYourWorthPlugin.showCompletion(
            player,
            TITLE,
            rewards.map { it.second } + if (player.isWarrior) listOf(
                "Level 20 Attack, Strength and Defence",
                "Level 20 Hitpoints and Prayer",
                "Level 10 Slayer",
            ) else emptyList(),
        )
    }

    private fun eligible(player: Player): Boolean =
        (player.isWarrior || player.isPriest) && ShadowsOverDraynorPlugin.isComplete(player)

    private fun ready(player: Player): Boolean =
        (player.attr[scouts] ?: 0) >= SCOUTS_REQUIRED && (player.attr[rampagers] ?: 0) >= RAMPAGERS_REQUIRED

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }
}
