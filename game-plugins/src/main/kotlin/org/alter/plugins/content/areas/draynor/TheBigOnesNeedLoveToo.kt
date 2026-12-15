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

internal object TheBigOnesNeedLoveToo {
    private const val TITLE = "The Big Ones Need Love Too"
    private const val REQUIRED_TANKS = 3
    private val kills = AttributeKey<Int>("the_big_ones_need_love_too_tank_kills")
    private val completed = AttributeKey<Boolean>("the_big_ones_need_love_too_completed")
    private val rewarded = AttributeKey<Boolean>("the_big_ones_need_love_too_rewarded")
    private val rewards = listOf(
        "item.amulet_of_the_blood_touch" to "Amulet of the blood touch",
        "item.cape_of_the_flowing_blood" to "Cape of the flowing blood",
        "item.vampyric_bleed" to "Vampyric Bleed",
    )

    suspend fun talk(dialog: QueueTask, player: Player, oldMan: Int) = with(dialog) {
        when {
            player.attr[completed] == true && player.attr[rewarded] != true -> {
                chatNpc(player, "You've proven we can overcome the manor's heavier defences. I've set aside a reward for you.", oldMan)
                complete(player)
            }
            player.attr[completed] == true ->
                chatNpc(player, "You've proven we can overcome the manor's heavier defences. Now we know we stand a chance.", oldMan)
            !player.attr.has(kills) -> {
                chatNpc(player, "Ah, adventurer! It appears our vampyre friends have brought along some rather sizeable reinforcements.", oldMan)
                chatPlayer(player, "How sizeable are we talking?")
                chatNpc(player, "Three enormous vampyres have been spotted outside Draynor Manor. We've taken to calling them tanks, on account of their rather intimidating stature.", oldMan)
                chatPlayer(player, "I take it you want me to get rid of them?")
                chatNpc(player, "Quite right! Before we even consider launching an assault on the manor, we need to know whether we can overcome its heavier defences.", oldMan)
                chatNpc(player, "I'd like you to put your abilities to the test and see if you can take down all three of these brutes.", oldMan)
                chatPlayer(player, "And what if I can't?")
                chatNpc(player, "Well, then I suppose attacking the manor would be a rather short-lived endeavour.", oldMan)
                chatPlayer(player, "Very reassuring...")
                chatNpc(player, "Oh, come now! The big ones need love too. Preferably delivered at the sharp end of a weapon.", oldMan)
                chatNpc(player, "If you manage to defeat all three, we might just stand a chance at taking the fight to Draynor Manor itself.", oldMan)
                chatPlayer(player, "I'll see what I can do.")
                chatNpc(player, "Excellent! Do try to return in one piece. Finding another adventurer of your calibre would be terribly inconvenient.", oldMan)
                if (!eligible(player) || player.attr.has(kills)) return@with
                player.attr[kills] = 0
                save(player)
                refreshTracker(player)
                player.message("Quest started: $TITLE.")
            }
            player.attr[kills] != REQUIRED_TANKS -> {
                chatNpc(player, "You've defeated ${player.attr[kills]}/$REQUIRED_TANKS Vampyre Tanks. Come back when you've dealt with all three.", oldMan)
            }
            else -> {
                chatNpc(player, "All three tanks defeated? Splendid. You've shown we can overcome their heavier defences. Now we can think about taking the fight to the manor.", oldMan)
                complete(player)
            }
        }
    }

    fun recordKill(npc: Npc) {
        if (npc.spawnTile !in DraynorVyrewatchPlugin.tankSpawns) return
        val player = npc.attr[KILLER_ATTR]?.get() as? Client ?: return
        if (!eligible(player) || player.attr[completed] == true) return
        val count = player.attr[kills] ?: return
        if (count >= REQUIRED_TANKS) return
        player.attr[kills] = count + 1
        save(player)
        refreshTracker(player)
        if (count + 1 == REQUIRED_TANKS) player.message("Objective complete! Return to the Wise Old Man.")
    }

    fun refreshTracker(player: Player) {
        if (!eligible(player) || player.attr[completed] == true) return
        val count = player.attr[kills] ?: return
        ObjectiveTracker.show(player, ObjectiveTracker.Kind.KILLS, DraynorVyrewatchPacking.TANK, count, REQUIRED_TANKS, priority = true)
    }

    fun reset(player: Player) {
        if (player.attr.has(kills) && player.attr[completed] != true) ObjectiveTracker.clearPriority(player)
        player.attr.remove(kills)
        player.attr.remove(completed)
        player.attr.remove(rewarded)
    }

    private fun complete(player: Player) {
        if (!eligible(player) || player.attr[rewarded] == true) return
        val alreadyComplete = player.attr[completed] == true
        if (!alreadyComplete && player.attr[kills] != REQUIRED_TANKS) return
        val rewards = if (player.isPriest) PriestDraynorRewards.pactAccessories else rewards
        if (player.inventory.freeSlotCount + player.bank.freeSlotCount < rewards.size) {
            player.message("Free up three spaces across your inventory and bank, then speak to the Wise Old Man again.")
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
            for (skill in listOf(Skills.STRENGTH, Skills.ATTACK, Skills.DEFENCE, Skills.HITPOINTS, Skills.PRAYER, Skills.SLAYER)) {
                val level = if (skill == Skills.SLAYER) 20 else 25
                if (skills.getBaseLevel(skill) < level) skills.setBaseLevel(skill, level)
            }
            player.calculateAndSetCombatLevel()
        }
        player.attr[completed] = true
        player.attr[rewarded] = true
        save(player)
        ObjectiveTracker.clearPriority(player)
        ProveYourWorthPlugin.refreshQuestInterface(player)
        player.message(if (alreadyComplete) "You received your rewards for $TITLE." else "Quest complete: $TITLE.")
        ProveYourWorthPlugin.showCompletion(
            player,
            TITLE,
            rewards.map { it.second } + if (player.isWarrior) listOf(
                "Level 25 Attack, Strength and Defence",
                "Level 25 Hitpoints and Prayer",
                "Level 20 Slayer",
            ) else emptyList(),
        )
    }

    private fun eligible(player: Player): Boolean =
        (player.isWarrior || player.isPriest) && TheyAreNear.isComplete(player)

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }
}
