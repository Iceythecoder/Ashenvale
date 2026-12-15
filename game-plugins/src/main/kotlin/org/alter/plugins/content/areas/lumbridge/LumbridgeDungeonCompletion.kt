package org.alter.plugins.content.areas.lumbridge

import org.alter.game.model.LockState
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Client
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.queue.TaskPriority
import org.alter.game.saving.PlayerSaving
import org.alter.plugins.content.areas.lumbridge.spawns.CourtyardNpc
import org.alter.rscm.RSCM.getRSCM

internal object LumbridgeDungeonCompletion {
    private const val PENDING = 1
    private const val CELEBRATED = 2
    private val progress = AttributeKey<Int>("lumbridge_dungeon_completion")

    fun complete(player: Player) {
        player.resetInteractions()
        player.lastKnownRegionBase = null
        player.moveTo(player.world.gameContext.home)
        if (!player.attr.has(progress)) player.attr[progress] = PENDING
        save(player)
        celebrateIfPending(player)
    }

    fun celebrateIfPending(player: Player) {
        if (player.attr[progress] != PENDING) return
        val world = player.world
        if (!player.tile.isWithinRadius(world.gameContext.home, 2)) return

        player.queue(TaskPriority.STRONG) {
            val priorLock = player.lock
            player.lock = LockState.FULL_WITH_LOGOUT
            finishAction = {
                if (player.lock == LockState.FULL_WITH_LOGOUT) player.lock = priorLock
            }
            // Give the overworld rebuild time to add the Guide and tutors to the client's scene.
            wait(2)
            if (player.attr[progress] != PENDING || !player.tile.isWithinRadius(world.gameContext.home, 2)) return@queue

            val ids = CourtyardNpc.entries.associate { getRSCM(it.npc) to it.tile }
            val line = "Good job ${player.username}, you are now the hero of Lumbridge!"
            world.npcs.forEach { resident ->
                if (resident.owner == null && ids[resident.id] == resident.spawnTile) resident.forceChat(line)
            }
            player.attr[progress] = CELEBRATED
            save(player)
        }
    }

    fun reset(player: Player) {
        player.attr.remove(progress)
    }

    private fun save(player: Player) {
        if (player is Client) PlayerSaving.savePlayer(player)
    }
}
