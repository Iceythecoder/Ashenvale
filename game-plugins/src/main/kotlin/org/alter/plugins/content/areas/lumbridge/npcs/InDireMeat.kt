package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.api.ext.message
import org.alter.api.ext.options
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.timer.TimerKey
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.interfaces.quest.ObjectiveTracker
import org.alter.plugins.content.interfaces.quest.QuestIndicator
import org.alter.rscm.RSCM.getRSCM

internal object InDireMeat {
    val trackerTimer = TimerKey()
    private const val TITLE = "In dire meat!"
    private const val REQUIRED_BEEF = 10
    private const val GATHERING = 1
    private const val HANDED_IN = 2
    private const val COMPLETE = 3
    private const val BEEF = "item.raw_beef"
    private val stage = AttributeKey<Int>("in_dire_meat_stage")
    private val lastCount = AttributeKey<Int>()
    private val arcaneRewardsGranted = AttributeKey<Boolean>("in_dire_meat_arcane_rewards_granted")

    private fun arcaneRewards(player: Player) = mapOf(
        (if (player.isPriest) "item.blessing_of_the_arcane_growth_white" else "item.blessing_of_the_arcane_growth_blue") to
            "Blessing of the arcane growth",
        "item.ring_of_the_lost_arcane" to "Ring of the lost arcane",
    )
    private val rewards = mapOf(
        "item.blessing_of_growing_strength" to "Blessing of growing strength",
        "item.ring_of_the_growing_strength" to "Ring of the growing strength",
    )

    suspend fun talk(dialog: QueueTask, player: Player) = with(dialog) {
        val tutor = player.lumbridgeQuestTutorId()
        val rank = if (player.isWarrior) "Squire" else "recruit"
        when (player.attr[stage]) {
            null -> {
                chatNpc(player, "Ah, $rank! Just the person I was looking for. Lumbridge Castle is in dire need of meat, and I have a task for you.", tutor)
                chatNpc(player, "Head over to the nearby cow field, slay ten cows and bring me ten pieces of raw beef. Let's put your training to good use!", tutor)
                if (options(player, "Leave it to me!", "Maybe another time.", title = "Accept In dire meat!?") != 1 ||
                    !player.hasLumbridgeQuestPath || player.attr.has(stage)
                ) return@with
                player.attr[stage] = GATHERING
                save(player)
                refreshInterface(player)
                chatNpc(player, "Excellent! Return to me once you've gathered the meat. The castle is counting on you.", tutor)
            }
            GATHERING -> {
                val remaining = REQUIRED_BEEF - beefCount(player)
                if (remaining > 0) {
                    chatNpc(player, "How's the hunt coming along, $rank? Have you gathered the meat for the castle?", tutor)
                    chatPlayer(player, "Not yet. I'm still gathering the meat.")
                    chatNpc(player, "You still need $remaining more pieces of raw beef. Return to me when you have all ten.", tutor)
                    return@with
                }
                chatNpc(player, "Welcome back, $rank! Have you brought the meat for the castle?", tutor)
                chatPlayer(player, "Yes! I've brought the ten pieces of raw beef you requested.")
                if (options(player, "Yes, here you go.", "Not right now.", title = "Hand over 10 pieces of raw beef?") != 1 ||
                    !player.hasLumbridgeQuestPath || player.attr[stage] != GATHERING
                ) return@with
                val removed = player.inventory.remove(BEEF, REQUIRED_BEEF, assureFullRemoval = true)
                if (removed.completed != REQUIRED_BEEF) {
                    player.message("You need ten pieces of raw beef in your inventory.")
                    return@with
                }
                player.attr[stage] = HANDED_IN
                save(player)
                refreshInterface(player)
                completeQuest(this, player, tutor)
            }
            HANDED_IN -> completeQuest(this, player, tutor)
            COMPLETE -> {
                grantMissingArcaneRewards(player)
                ThosePeskyGoblins.talk(this, player)
            }
        }
    }

    private suspend fun completeQuest(dialog: QueueTask, player: Player, tutor: Int) = with(dialog) {
        val rank = if (player.isWarrior) "Warrior" else "recruit"
        chatNpc(player, "Good job, $rank! Now we can feed the fellow warriors of the castle and raise our forces against those pesky goblins!", tutor)
        if (!player.hasLumbridgeQuestPath || player.attr[stage] != HANDED_IN) return@with
        val questRewards = if (player.isWarrior) rewards else arcaneRewards(player)
        if (player.inventory.freeSlotCount < questRewards.size) {
            player.message("You need two free inventory spaces to claim your rewards.")
            return@with
        }
        questRewards.keys.map { getRSCM(it) }.forEach { player.inventory.add(it) }
        player.attr[stage] = COMPLETE
        if (!player.isWarrior) player.attr[arcaneRewardsGranted] = true
        save(player)
        refreshInterface(player)
        ProveYourWorthPlugin.showCompletion(player, TITLE, questRewards.values.toList())
    }

    fun grantMissingArcaneRewards(player: Player) {
        if (!player.hasLumbridgeQuestPath || player.isWarrior || !isComplete(player) || player.attr[arcaneRewardsGranted] == true) return
        val missing = arcaneRewards(player).keys.map { getRSCM(it) }.filter { id ->
            !player.inventory.contains(id) && !player.bank.contains(id) && !player.equipment.contains(id)
        }

        if (missing.size > player.inventory.freeSlotCount + player.bank.freeSlotCount) {
            player.message("Make room in your inventory or bank and speak to the Magic Tutor to claim your arcane rewards.")
            return
        }

        var banked = false
        for (id in missing) {
            if (player.inventory.freeSlotCount > 0) {
                player.inventory.add(id)
            } else {
                player.bank.add(id)
                banked = true
            }
        }
        player.attr[arcaneRewardsGranted] = true
        save(player)
        if (missing.isNotEmpty()) {
            player.message(if (banked) "Your arcane rewards were delivered. Check your inventory and bank." else "You received your In dire meat! arcane rewards.")
        }
    }

    fun updateTracker(player: Player) {
        if (player.attr[stage] != GATHERING || !player.hasLumbridgeQuestPath) return
        if (player.attr[lastCount] != beefCount(player)) refreshInterface(player)
        player.timers[trackerTimer] = 1
    }

    fun refreshInterface(player: Player) {
        if (isComplete(player)) {
            ThosePeskyGoblins.refreshInterface(player)
            return
        }
        val progress = if (player.attr[stage] == HANDED_IN) REQUIRED_BEEF else beefCount(player)
        val status = when (player.attr[stage]) {
            null -> QuestIndicator.Status.AVAILABLE
            GATHERING -> if (progress == REQUIRED_BEEF) QuestIndicator.Status.READY else QuestIndicator.Status.HIDDEN
            HANDED_IN -> QuestIndicator.Status.READY
            else -> QuestIndicator.Status.HIDDEN
        }
        if (player.attr[stage] == GATHERING || player.attr[stage] == HANDED_IN) {
            ObjectiveTracker.show(player, ObjectiveTracker.Kind.LOOT, getRSCM(BEEF), progress, REQUIRED_BEEF)
            player.attr[lastCount] = progress
        } else {
            ObjectiveTracker.hide(player)
        }
        if (player.attr[stage] == GATHERING) {
            player.timers[trackerTimer] = 1
        } else {
            player.timers.remove(trackerTimer)
        }
        QuestIndicator.update(player, player.lumbridgeQuestTutorId(), status)
    }

    fun isComplete(player: Player): Boolean = player.attr[stage] == COMPLETE

    fun resetProgress(player: Player) {
        player.attr.remove(stage)
        player.attr.remove(arcaneRewardsGranted)
        player.attr.remove(lastCount)
        player.timers.remove(trackerTimer)
    }

    private fun beefCount(player: Player): Int = player.inventory.getItemCount(getRSCM(BEEF)).coerceAtMost(REQUIRED_BEEF)

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }
}
