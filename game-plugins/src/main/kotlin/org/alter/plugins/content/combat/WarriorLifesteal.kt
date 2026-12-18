package org.alter.plugins.content.combat

import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.bits.INFINITE_VARS_STORAGE
import org.alter.game.model.bits.InfiniteVarsType
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player

internal object WarriorLifesteal {
    private const val HEALING_PER_THOUSAND = 35
    private val remainder = AttributeKey<Int>(resetOnDeath = true)

    fun apply(player: Player, target: Pawn, damage: Int) {
        if (!player.isWarrior || !player.isOnline || !player.isAlive() || damage <= 0 ||
            INFINITE_VARS_STORAGE.get(target, InfiniteVarsType.HP) != 0
        ) return
        val missing = player.getMaxHp() - player.getCurrentHp()
        if (missing <= 0) return

        // Carry fractional healing between hits so small attacks earn the same rate.
        val earned = (player.attr[remainder] ?: 0) + damage * HEALING_PER_THOUSAND
        player.attr[remainder] = earned % 1000
        val healing = minOf(missing, earned / 1000)
        if (healing > 0) player.setCurrentHp(player.getCurrentHp() + healing)
    }

    fun reset(player: Player) {
        player.attr.remove(remainder)
    }
}
