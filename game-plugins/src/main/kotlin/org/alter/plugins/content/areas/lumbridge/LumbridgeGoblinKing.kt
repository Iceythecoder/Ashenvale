package org.alter.plugins.content.areas.lumbridge

import org.alter.api.cfg.Animation
import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.api.ext.message
import org.alter.game.info.NpcInfo
import org.alter.game.model.Direction
import org.alter.game.model.LockState
import org.alter.game.model.Tile
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.KILLER_ATTR
import org.alter.game.model.attr.GROUNDITEM_PICKUP_TRANSACTION
import org.alter.game.model.attr.INTERACTING_GROUNDITEM_ATTR
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.GroundItem
import org.alter.game.model.entity.Player
import org.alter.game.model.instance.InstancedMap
import org.alter.game.model.move.stopMovement
import org.alter.game.model.queue.TaskPriority
import org.alter.plugins.content.areas.draynor.PriestDraynorRewards
import org.alter.rscm.RSCM.getRSCM

internal object LumbridgeGoblinKing {
    val playerEntry = Tile(3211, 9616)
    val kingSpawn = Tile(3212, 9616)
    private val encounter = AttributeKey<Encounter>()
    private const val HITPOINTS = 100

    private class Encounter(val map: InstancedMap, val king: Npc) {
        var introduced = false
        var reward: GroundItem? = null
    }

    fun onDeath(npc: Npc) {
        val player = npc.owner ?: return
        val state = player.attr[encounter] ?: return
        if (state.king !== npc || !state.introduced || npc.attr[KILLER_ATTR]?.get() !== player) return
        if (player.world.instanceAllocator.getMap(player.tile) !== state.map) return
        val reward = when {
            player.isWarrior -> "item.forgotten_vampire_slasher_t1" to "Fang of the Dawn"
            player.isPriest -> PriestDraynorRewards.staff
            else -> null
        }
        if (reward != null) {
            val (item, name) = reward
            val loot = GroundItem(getRSCM(item), 1, npc.tile, player).apply {
                staysPrivate = true
                ownerShipType = 1
                timeUntilPublic = player.world.gameContext.gItemDespawnDelay
                timeUntilDespawn = player.world.gameContext.gItemDespawnDelay
            }
            state.reward = loot
            player.world.spawn(loot)
            player.message("Pick up $name to return to Lumbridge.")
        } else {
            LumbridgeDungeonCompletion.complete(player)
        }
    }

    fun onRewardPickup(player: Player) {
        val state = player.attr[encounter] ?: return
        val loot = state.reward ?: return
        if (player.attr[INTERACTING_GROUNDITEM_ATTR]?.get() !== loot) return
        val pickup = player.attr[GROUNDITEM_PICKUP_TRANSACTION]?.get() ?: return
        if (pickup.completed != 1 || pickup.items.none { it.item.id == loot.item }) return
        state.reward = null
        LumbridgeDungeonCompletion.complete(player)
    }

    fun enter(player: Player, map: InstancedMap, spawnTile: Tile) {
        val world = player.world
        val prior = player.attr[encounter]
        val state = if (prior?.map === map) {
            prior
        } else {
            val king = Npc(player, getRSCM("npc.goblin_king"), spawnTile, world)
            king.lastFacingDirection = Direction.WEST
            king.attackableOverride = false
            king.lock = LockState.FULL
            king.setActive(true)
            if (!world.spawn(king)) return

            val normal = checkNotNull(world.plugins.npcCombatDefs[getRSCM("npc.goblin_3028")])
            king.combatDef = normal.copy(hitpoints = HITPOINTS, respawnDelay = 0)
            normal.bonuses.forEachIndexed { index, bonus -> king.equipmentBonuses[index] = bonus }
            king.setCurrentHp(HITPOINTS)
            king.respawns = false
            NpcInfo(king).setAllOpsInvisible()
            Encounter(map, king).also { player.attr[encounter] = it }
        }

        if (state.introduced) return
        val king = state.king
        player.queue(TaskPriority.STRONG) {
            val previousLock = player.lock
            player.stopMovement()
            player.lock = LockState.FULL_WITH_LOGOUT
            finishAction = {
                if (player.lock == LockState.FULL_WITH_LOGOUT) player.lock = previousLock
            }
            wait(1)
            if (world.instanceAllocator.getMap(player.tile) !== map) return@queue

            chatNpc(player, "*Burp!* Oooh... King ate too much human food. Me belly feels like it gonna burst!", king.id, Animation.CHAT_DOWN3)
            chatPlayer(player, "Good grief! You're enormous! Have you eaten the entire castle's food supply?", Animation.CHAT_SHOCK4)
            chatNpc(player, "Bread, cheese, meat, pies! All belongs to king now! Me never eaten so much in me life!", king.id, Animation.CHAT_HAPPY3)
            chatPlayer(player, "Well, your army has been defeated. And judging by the size of you, I doubt you'll be putting up much of a fight.", Animation.CHAT_HAPPY3)
            chatNpc(player, "YOU CALL KING FAT?! Me not fat! Me BIG and STRONG!", king.id, Animation.CHAT_ANGRY3)
            chatPlayer(player, "Let's hope you can still lift your weapon.", Animation.CHAT_SUSPICIOUS2)
            chatNpc(player, "KING SMASH HUMAN! Then... maybe have little nap.", king.id, Animation.CHAT_VERYMAD)

            state.introduced = true
            king.attackableOverride = null
            king.unlock()
            NpcInfo(king).setAllOpsVisible()
            if (world.instanceAllocator.getMap(player.tile) === map) king.attack(player)
        }
    }
}
