package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.Skills

import org.alter.api.ext.*
import org.alter.api.cfg.Animation
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.timer.TimerKey
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.combat.ArcaneSigil
import org.alter.plugins.content.combat.RapidStrike
import org.alter.plugins.content.interfaces.quest.ObjectiveTracker
import org.alter.plugins.content.interfaces.quest.QuestIndicator
import org.alter.rscm.RSCM.getRSCM

internal object ThosePeskyGoblins {
    val goblins = listOf("npc.goblin_3028", "npc.goblin_2246", "npc.goblin_2248", "npc.goblin_2484", "npc.goblin_3039", "npc.goblin_3054")
    val trackerTimer = TimerKey()
    private const val TITLE = "Those pesky goblins!"
    private const val MAIL = "item.goblin_mail"
    private const val REQUIRED_KILLS = 15
    private const val REQUIRED_MAIL = 5
    private val kills = AttributeKey<Int>("those_pesky_goblins_kills")
    private val handedIn = AttributeKey<Boolean>("those_pesky_goblins_handed_in")
    private val completed = AttributeKey<Boolean>("those_pesky_goblins_completed")
    private val levelsGranted = AttributeKey<Boolean>("those_pesky_goblins_levels_granted")
    private val itemsReconciled = AttributeKey<Boolean>("those_pesky_goblins_items_reconciled")
    private val instanceRapidStrike = AttributeKey<Boolean>("lumbridge_instance_rapid_strike")
    private val lastMail = AttributeKey<Int>()
    private const val RAPID_STRIKE = "item.rapid_strike"
    private val rewards = listOf("item.goblin_destroyer", RAPID_STRIKE)

    fun combatAnimations(goblin: String): NpcCombatDef {
        val staff = goblin == "npc.goblin_2248" || goblin == "npc.goblin_2484"
        val attack = when {
            staff -> Animation.GOBLIN_STAFF_ATTACK
            goblin == "npc.goblin_2246" -> Animation.GOBLIN_WEAPON_ATTACK
            else -> Animation.GOBLIN_PUNCH
        }
        return NpcCombatDef.DEFAULT.copy(
            attackAnimation = attack,
            blockAnimation = if (staff) Animation.GOBLIN_STAFF_DEFEND else Animation.GOBLIN_DEFEND,
            deathAnimation = listOf(if (staff) Animation.GOBLIN_STAFF_DEATH else Animation.GOBLIN_DEATH),
        )
    }

    fun onGoblinDeath(npc: Npc) {
        val spawn = npc.spawnTile
        if (spawn.height != 0 || spawn.x !in 3221..3264 || spawn.z !in 3230..3271) return
        val killer = npc.attr[KILLER_ATTR]?.get() as? Player
        if (npc.world.random.nextBoolean()) {
            npc.world.spawn(GroundItem(getRSCM(MAIL), 1, npc.tile, killer))
        }
        val client = killer as? Client ?: return
        if (!client.hasLumbridgeQuestPath || !InDireMeat.isComplete(client) || client.attr[handedIn] == true) return
        val slain = client.attr[kills] ?: return
        if (slain >= REQUIRED_KILLS) return
        client.attr[kills] = slain + 1
        PlayerSaving.savePlayer(client)
        client.message("Goblins slain: ${slain + 1}/$REQUIRED_KILLS.")
        refreshInterface(client)
    }

    suspend fun talk(dialog: QueueTask, player: Player) = with(dialog) {
        val tutor = player.lumbridgeQuestTutorId()
        val slain = player.attr[kills]
        val mail = mailCount(player)
        val rank = if (player.isWarrior) "Squire" else "recruit"
        when {
            player.attr[completed] == true -> {
                grantPreviouslyCompletedRewards(player)
                val greeting = if (player.isWarrior) "Ah, the Goblin Destroyer himself! Keep that blade sharp, Squire."
                    else "Good to see you again, recruit. The castle is safer thanks to you."
                chatNpc(player, "$greeting There are plenty more battles ahead.", tutor)
            }
            player.attr[handedIn] == true -> finish(this, player, tutor)
            slain == null -> {
                chatNpc(player, "Ah, $rank! We've got a bit of a problem. Those pesky goblin scouts are getting closer and closer to Lumbridge Castle.", tutor)
                chatNpc(player, "It's about time we showed them that Lumbridge is a force to be reckoned with!", tutor)
                chatNpc(player, "Slay fifteen goblins and bring me five pieces of goblin mail as proof of your efforts. That ought to send them a message!", tutor)
                if (options(player, "Those goblins won't know what hit them!", "Maybe another time.", title = "Begin Those pesky goblins!") != 1 ||
                    !player.hasLumbridgeQuestPath || !InDireMeat.isComplete(player) || player.attr.has(kills)
                ) return@with
                player.attr[kills] = 0
                save(player)
                refreshInterface(player)
                val defender = if (player.isWarrior) "what a Warrior of Lumbridge is made of" else "what you're made of"
                chatNpc(player, "That's the spirit, $rank! Show those green-skinned troublemakers $defender.", tutor)
            }
            slain == REQUIRED_KILLS && mail == REQUIRED_MAIL -> {
                chatNpc(player, "Welcome back, $rank! Word of your efforts has already reached the castle. Have you brought the goblin mail?", tutor)
                chatPlayer(player, "Fifteen goblins slain and five pieces of goblin mail, just as you requested!")
                if (options(player, "Yes, here you go.", "Not right now.", title = "Hand over 5 pieces of goblin mail?") != 1 ||
                    !player.hasLumbridgeQuestPath || !InDireMeat.isComplete(player) || player.attr[handedIn] == true ||
                    player.attr[kills] != REQUIRED_KILLS
                ) return@with
                if (player.inventory.remove(MAIL, REQUIRED_MAIL, assureFullRemoval = true).completed != REQUIRED_MAIL) {
                    player.message("You need five pieces of goblin mail in your inventory.")
                    return@with
                }
                player.attr[handedIn] = true
                save(player)
                refreshInterface(player)
                finish(this, player, tutor)
            }
            slain == REQUIRED_KILLS -> {
                chatNpc(player, "Fifteen goblins already? Impressive! But I'll still need those pieces of goblin mail.", tutor)
                chatNpc(player, "Bring me another ${REQUIRED_MAIL - mail} and we'll call this a job well done.", tutor)
            }
            mail == REQUIRED_MAIL -> {
                chatNpc(player, "I see you've gathered enough goblin mail, but your task isn't quite finished.", tutor)
                chatNpc(player, "Slay another ${REQUIRED_KILLS - slain} goblins. We need to make sure they think twice before approaching the castle again!", tutor)
            }
            else -> {
                chatNpc(player, "How goes the battle, $rank? Have you taught those goblins a lesson yet?", tutor)
                chatPlayer(player, "Not quite. I'm still working on it.")
                chatNpc(player, "You've slain $slain/$REQUIRED_KILLS goblins and gathered $mail/$REQUIRED_MAIL pieces of goblin mail. Keep at it, $rank!", tutor)
            }
        }
    }

    private suspend fun finish(dialog: QueueTask, player: Player, tutor: Int) = with(dialog) {
        chatNpc(player, "Excellent work! Those pesky goblins won't be marching towards our castle anytime soon.", tutor)
        if (player.isWarrior) {
            chatNpc(player, "You've proven yourself worthy of something better than an ordinary blade. I have a weapon here that seems rather fitting for someone of your talents.", tutor)
            chatNpc(player, "I call it the Goblin Destroyer. May it serve you well in the battles ahead!", tutor)
            chatNpc(player, "Your training has also reached an important milestone. You're ready to learn your first Warrior perk: Rapid Strike.", tutor)
            chatNpc(player, "You're becoming quite the Warrior, Squire. Keep this up, and one day you might even surpass me!", tutor)
        } else {
            chatNpc(player, "You've made Lumbridge safer. Keep honing your magic. The castle may need your help again.", tutor)
        }
        if (!player.hasLumbridgeQuestPath || !InDireMeat.isComplete(player) || player.attr[handedIn] != true || player.attr[completed] == true) return@with
        val items = if (player.isWarrior) rewards.filter { it != RAPID_STRIKE || !ownsSigil(player) } else rewardItems(player)
        if (player.inventory.freeSlotCount < items.size) {
            player.message("Free up inventory space to claim your quest rewards.")
            return@with
        }
        items.forEach { player.inventory.add(getRSCM(it)) }
        player.attr[completed] = true
        player.attr[itemsReconciled] = true
        grantLevelRewards(player)
        save(player)
        refreshInterface(player)
        val rewardLines = if (player.isWarrior) listOf(
            "Goblin Destroyer",
            "Warrior perk unlocked: Rapid Strike",
            "Level 10 Attack, Strength and Defence",
            "Level 10 Prayer",
            "Level 15 Hitpoints",
            "Level 5 Slayer",
        ) else listOf(
            checkNotNull(ArcaneSigil.forPlayer(player)).title,
            "Level 10 Magic and Defence",
            "Level 15 Hitpoints",
            "Level 5 Slayer",
        )
        ProveYourWorthPlugin.showCompletion(player, TITLE, rewardLines)
    }

    fun isComplete(player: Player): Boolean = player.attr[completed] == true

    private fun rewardItems(player: Player): List<String> =
        if (player.isWarrior) rewards else listOfNotNull(ArcaneSigil.forPlayer(player)?.item)

    fun grantPreviouslyCompletedRewards(player: Player) {
        if (!player.hasLumbridgeQuestPath || !isComplete(player)) return
        if (player.attr[levelsGranted] != true) {
            grantLevelRewards(player)
            save(player)
            val combatSkills = if (player.isWarrior) "Attack, Strength, Defence and Prayer" else "Magic and Defence"
            player.message("Those pesky goblins! rewards: level 10 $combatSkills, level 15 Hitpoints, and level 5 Slayer.")
        }
        if (player.attr[itemsReconciled] == true) return
        val missing = rewardItems(player).map { getRSCM(it) }.filter { id ->
            !player.inventory.contains(id) && !player.equipment.contains(id) && !player.bank.contains(id)
        }
        if (player.inventory.freeSlotCount < missing.size) {
            val tutor = if (player.isWarrior) "Melee Tutor" else "Magic Tutor"
            player.message("Free up ${missing.size} inventory spaces and speak to the $tutor to receive your missing quest rewards.")
            return
        }
        missing.forEach { player.inventory.add(it) }
        player.attr[itemsReconciled] = true
        save(player)
    }

    private fun grantLevelRewards(player: Player) {
        raiseRewardLevels(player)
        player.attr[levelsGranted] = true
    }

    fun grantInstanceAccess(player: Player) {
        if (!player.isWarrior) return
        var changed = raiseRewardLevels(player)
        if (!hasUnlockedRapidStrike(player)) {
            player.attr[instanceRapidStrike] = true
            changed = true
        }
        val sigil = getRSCM(RAPID_STRIKE)
        if (!ownsSigil(player)) {
            when {
                player.inventory.add(sigil).completed == 1 -> changed = true
                player.bank.add(sigil).completed == 1 -> {
                    changed = true
                    player.message("Your Rapid Strike sigil was sent to your bank.")
                }
                else -> player.message("Free up a slot and use ::lumbinstance again to collect Rapid Strike.")
            }
        }
        if (changed) save(player)
    }

    private fun raiseRewardLevels(player: Player): Boolean {
        val skills = player.getSkills()
        var changed = false
        val classLevels = if (player.isWarrior) {
            mapOf(Skills.ATTACK to 10, Skills.STRENGTH to 10, Skills.PRAYER to 10)
        } else {
            mapOf(Skills.MAGIC to 10)
        }
        val minimumLevels = classLevels + mapOf(Skills.DEFENCE to 10, Skills.HITPOINTS to 15, Skills.SLAYER to 5)
        for ((skill, level) in minimumLevels) {
            if (skills.getBaseLevel(skill) < level) {
                skills.setBaseLevel(skill, level)
                changed = true
            }
        }
        if (changed) player.calculateAndSetCombatLevel()
        return changed
    }

    fun refreshInterface(player: Player) {
        val slain = player.attr[kills]
        val mail = if (player.attr[handedIn] == true) REQUIRED_MAIL else mailCount(player)
        if (slain == null || player.attr[completed] == true) {
            ObjectiveTracker.hide(player)
            player.timers.remove(trackerTimer)
        } else {
            ObjectiveTracker.showPair(
                player,
                ObjectiveTracker.Objective(ObjectiveTracker.Kind.KILLS, getRSCM(goblins.first()), slain, REQUIRED_KILLS),
                ObjectiveTracker.Objective(ObjectiveTracker.Kind.LOOT, getRSCM(MAIL), mail, REQUIRED_MAIL),
            )
            player.attr[lastMail] = mail
            if (player.attr[handedIn] != true) player.timers[trackerTimer] = 1 else player.timers.remove(trackerTimer)
        }
        val status = when {
            player.attr[completed] == true -> QuestIndicator.Status.HIDDEN
            slain == null -> QuestIndicator.Status.AVAILABLE
            slain == REQUIRED_KILLS && mail == REQUIRED_MAIL -> QuestIndicator.Status.READY
            else -> QuestIndicator.Status.HIDDEN
        }
        QuestIndicator.update(player, player.lumbridgeQuestTutorId(), status)
    }

    fun updateTracker(player: Player) {
        if (!player.hasLumbridgeQuestPath || !player.attr.has(kills) || player.attr[handedIn] == true) return
        if (player.attr[lastMail] != mailCount(player)) refreshInterface(player)
        player.timers[trackerTimer] = 1
    }

    fun resetProgress(player: Player) {
        player.attr.remove(kills)
        player.attr.remove(handedIn)
        player.attr.remove(completed)
        player.attr.remove(levelsGranted)
        player.attr.remove(itemsReconciled)
        player.attr.remove(instanceRapidStrike)
        RapidStrike.reset(player)
        ArcaneSigil.reset(player)
        player.attr.remove(lastMail)
        player.timers.remove(trackerTimer)
    }

    fun hasUnlockedRapidStrike(player: Player): Boolean =
        player.isWarrior && (player.attr[completed] == true || player.attr[instanceRapidStrike] == true)

    private fun ownsSigil(player: Player): Boolean {
        val sigil = getRSCM(RAPID_STRIKE)
        return player.inventory.contains(sigil) || player.bank.contains(sigil)
    }

    private fun mailCount(player: Player): Int = player.inventory.getItemCount(getRSCM(MAIL)).coerceAtMost(REQUIRED_MAIL)

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }
}
