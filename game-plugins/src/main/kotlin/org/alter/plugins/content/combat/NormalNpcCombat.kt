package org.alter.plugins.content.combat

import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.move.hasMoveDestination
import org.alter.game.model.move.stopMovement
import org.alter.game.model.timer.TimerKey
import org.alter.plugins.content.areas.draynor.DraynorSurvivalPlugin
import java.lang.ref.WeakReference

internal object NormalNpcCombat {
    private const val COMBAT_TIMEOUT = 17
    private val lockTimer = TimerKey(resetOnDeath = true)
    private val opponentKey = AttributeKey<WeakReference<Pawn>>(resetOnDeath = true)

    fun canTarget(attacker: Pawn, target: Pawn): Boolean {
        if (isWaveEnemy(attacker) || isWaveEnemy(target)) return true
        if (opponent(attacker)?.let { it !== target } == true) {
            (attacker as? Player)?.message("You are already fighting another opponent.")
            return false
        }
        if (opponent(target)?.let { it !== attacker } == true) {
            (attacker as? Player)?.message("That opponent is already in combat.")
            return false
        }
        return true
    }

    fun engageMovingNpc(attacker: Player, npc: Npc) {
        if (npc.id !in NormalNpcList || !npc.hasMoveDestination() || npc.getCombatTarget()?.isAlive() == true ||
            !npc.lock.canAttack() || !Combat.canEngage(attacker, npc) || !canTarget(npc, attacker)
        ) return

        npc.stopMovement()
        npc.attack(attacker)
        if (npc.getCombatTarget() === attacker) recordAttack(attacker, npc)
    }

    fun recordAttack(attacker: Pawn, target: Pawn) {
        if (isWaveEnemy(attacker) || isWaveEnemy(target)) return
        val normalPair = attacker is Player && target is Npc && target.id in NormalNpcList ||
            attacker is Npc && attacker.id in NormalNpcList && target is Player
        if (!normalPair) return
        attacker.attr[opponentKey] = WeakReference(target)
        target.attr[opponentKey] = WeakReference(attacker)
        attacker.timers[lockTimer] = COMBAT_TIMEOUT
        target.timers[lockTimer] = COMBAT_TIMEOUT
    }

    fun release(npc: Npc) {
        val opponent = npc.attr[opponentKey]?.get()
        if (opponent?.attr?.get(opponentKey)?.get() === npc) {
            opponent.attr.remove(opponentKey)
            opponent.timers.remove(lockTimer)
        }
        npc.attr.remove(opponentKey)
        npc.timers.remove(lockTimer)
    }

    private fun isWaveEnemy(pawn: Pawn): Boolean =
        pawn is Npc && pawn.attr[DraynorSurvivalPlugin.WAVE_ENEMY] == true

    private fun opponent(pawn: Pawn): Pawn? {
        if (!pawn.timers.has(lockTimer)) return null
        val opponent = pawn.attr[opponentKey]?.get() ?: return null
        if (!opponent.isAlive() || pawn.tile.height != opponent.tile.height ||
            !opponent.timers.has(lockTimer) || opponent.attr[opponentKey]?.get() !== pawn
        ) return null
        return when (opponent) {
            is Player -> opponent.takeIf { it.isOnline }
            is Npc -> opponent.takeIf { it.isSpawned() }
            else -> null
        }
    }
}
