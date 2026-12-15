package org.alter.plugins.content.areas.lumbridge

import org.alter.api.cfg.Animation
import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.api.ext.message
import org.alter.game.info.NpcInfo
import org.alter.game.model.Direction
import org.alter.game.model.LockState
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.collision.add
import org.alter.game.model.collision.remove
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.instance.InstancedMap
import org.alter.game.model.move.MovementQueue.StepType
import org.alter.game.model.move.stopMovement
import org.alter.game.model.move.walkRoute
import org.alter.game.model.queue.QueueTask
import org.alter.plugins.content.areas.lumbridge.spawns.CourtyardNpc
import org.alter.rscm.RSCM.getRSCM
import org.rsmod.routefinder.flag.CollisionFlag
import java.util.ArrayDeque

internal object LumbridgeCourtyardEncounter {
    private val finishedMap = AttributeKey<InstancedMap>()
    private const val COMMANDER = "Infantry Commander"
    private const val ENTRY_X = 47
    // In the first allocation, the lead pair lands at (6443, 99) and (6443, 98).
    private const val LEAD_X = 43
    private const val ROAM_RADIUS = 6
    private val lanes = listOf(35, 34)

    suspend fun play(task: QueueTask, player: Player, map: InstancedMap) = with(task) {
        if (player.attr[finishedMap] === map) return@with
        val world = player.world
        val origin = map.area.bottomLeft
        val goblins = mutableListOf<Npc>()
        val gatePath = lanes.map { origin.transform(46, it) }
        val priorLock = player.lock
        var completed = false
        var gateOpen = false
        finishAction = {
            if (gateOpen) gatePath.forEach { world.collision.add(it, CollisionFlag.BLOCK_WALK) }
            if (!completed) goblins.forEach(world::remove)
            if (player.lock == LockState.FULL_WITH_LOGOUT) player.lock = priorLock
        }
        player.stopMovement()
        player.lock = LockState.FULL_WITH_LOGOUT
        gatePath.forEach { world.collision.remove(it, CollisionFlag.BLOCK_WALK) }
        gateOpen = true

        for (row in 0..2) {
            for ((lane, z) in lanes.withIndex()) {
                val isCommander = row == 0 && lane == 0
                val id = getRSCM("npc.goblin_3028")
                val destination = origin.transform(LEAD_X + row, z)
                val goblin = Npc(player, id, destination, world)
                goblin.tile = origin.transform(ENTRY_X, z)
                goblin.lastFacingDirection = Direction.WEST
                goblin.attackableOverride = false
                goblin.walkRadius = ROAM_RADIUS
                goblin.lock = LockState.FULL
                goblin.setActive(true)
                if (!world.spawn(goblin)) return@with
                goblin.respawns = false
                goblins.add(goblin)
                val info = NpcInfo(goblin)
                info.setAllOpsInvisible()
                if (isCommander) info.setName(COMMANDER)
                goblin.walkRoute(ArrayDeque(listOf(destination)), StepType.FORCED_WALK)
            }
            wait(1)
            if (!map.area.contains(player.tile)) return@with
        }

        repeat(4) {
            if (goblins.any { !it.tile.sameAs(it.spawnTile) }) wait(1)
        }
        if (goblins.any { !it.tile.sameAs(it.spawnTile) } || !map.area.contains(player.tile)) {
            player.message("The goblins could not enter the courtyard. Speak to the Guide to try again.")
            return@with
        }
        gatePath.forEach { world.collision.add(it, CollisionFlag.BLOCK_WALK) }
        gateOpen = false

        val commander = goblins.first().id
        val guide = getRSCM(CourtyardNpc.GUIDE.npc)
        chatNpc(player, "At last, our mighty king gets what he deserves!", commander, Animation.CHAT_HAPPY3, COMMANDER)
        chatNpc(player, "All the human food he can eat! He down in cellar having greatest feast ever!", commander, Animation.CHAT_ANGRY3, COMMANDER)
        chatNpc(player, "Did you hear that? The Goblin King is in the castle cellar!", guide, Animation.CHAT_SHOCK4)
        chatNpc(player, "We know where to find him now...", guide, Animation.CHAT_SHOCK3)
        chatNpc(player, "You no disturb king's feast! Me ordered to guard the courtyard!", commander, Animation.CHAT_ANGRY3, COMMANDER)
        chatNpc(player, "and me smash anyone who gets in way!!!", commander, Animation.CHAT_ANGRY4, COMMANDER)
        chatPlayer(player, "Then I'll deal with you first. I hope your king is enjoying his last meal.", Animation.CHAT_HAPPY3)
        chatPlayer(player, "I'll be sending him back to Bandos shortly!", Animation.CHAT_HAPPY3)

        for (goblin in goblins) {
            goblin.attackableOverride = null
            goblin.movementLeash = ROAM_RADIUS
            goblin.unlock()
            NpcInfo(goblin).setAllOpsVisible()
        }
        player.attr[finishedMap] = map
        LumbridgeCastleGuards.register(player, map, goblins)
        completed = true
    }
}
