package org.alter.plugins.content.combat

import org.alter.game.model.LockState
import org.alter.game.model.entity.Npc
import org.alter.game.model.move.MovementQueue.StepType
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.stopMovement
import org.alter.game.model.move.walkRoute
import org.alter.game.model.timer.TimerKey
import org.alter.plugins.content.areas.draynor.DraynorSurvivalPlugin

internal object NormalNpcLeash {
    private const val MAX_DISTANCE = 10
    private const val RECOVERY_MILLIS = 2_000
    val monitor = TimerKey()

    fun onSpawn(npc: Npc) {
        if (npc.id !in NormalNpcList || npc.attr[DraynorSurvivalPlugin.WAVE_ENEMY] == true) return
        npc.movementLeash = minOf(npc.movementLeash ?: MAX_DISTANCE, MAX_DISTANCE)
        if (npc.combatDef.hitpoints > 0) npc.timers[monitor] = 1
    }

    fun check(npc: Npc) {
        if (!npc.isAlive() || !npc.isSpawned()) return
        npc.timers[monitor] = 1
        if (npc.lock != LockState.NONE || !npc.isAttackable) return

        val spawn = npc.spawnTile
        val distance = npc.movementLeash ?: MAX_DISTANCE
        val target = npc.getCombatTarget()
        val outside = npc.tile.height != spawn.height || npc.tile.getDistance(spawn) > distance
        val dragged = target != null && target.isAlive() &&
            (target.tile.height != spawn.height || target.tile.getDistance(spawn) > distance)
        if (outside || dragged) returnToSpawn(npc)
    }

    private fun returnToSpawn(npc: Npc) {
        val world = npc.world
        val spawn = npc.spawnTile
        val index = npc.index
        val startingHp = npc.getCurrentHp()
        val maxHp = npc.getMaxHp()
        val cycleTime = world.gameContext.cycleTime
        val recoveryTicks = (RECOVERY_MILLIS + cycleTime - 1) / cycleTime

        npc.interruptQueues()
        npc.stopMovement()
        Combat.reset(npc)
        NormalNpcCombat.release(npc)
        npc.resetFacePawn()
        npc.clearHits()
        npc.damageMap.clear()
        npc.lock = LockState.FULL_WITH_DAMAGE_IMMUNITY

        if (npc.tile.height == spawn.height && npc.tile != spawn) {
            val route = world.smartRouteFinder.findRoute(
                level = spawn.height,
                srcX = npc.tile.x,
                srcZ = npc.tile.z,
                destX = spawn.x,
                destZ = spawn.z,
                srcSize = npc.getSize(),
            )
            npc.walkRoute(route, StepType.FAST_WALK)
        }

        val start = world.currentCycle
        world.queue {
            for (tick in 1..recoveryTicks) {
                wait { Math.floorMod(world.currentCycle - start, Int.MAX_VALUE) >= tick }
                if (npc.index != index || !npc.isAlive() || npc.lock != LockState.FULL_WITH_DAMAGE_IMMUNITY) return@queue
                val elapsed = minOf(tick * cycleTime, RECOVERY_MILLIS)
                npc.setCurrentHp(startingHp + ((maxHp - startingHp) * elapsed.toLong() / RECOVERY_MILLIS).toInt())
            }
            npc.stopMovement()
            if (npc.tile != spawn) npc.moveTo(spawn)
            npc.lock = LockState.NONE
        }
    }
}
