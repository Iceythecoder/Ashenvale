package org.alter.plugins.content.combat

import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.model.timer.ATTACK_DELAY
import org.alter.game.model.timer.TimerKey

internal object RapidStrike {
    private const val ATTACKS = 10
    private const val COOLDOWN_MILLIS = 30_000
    private val attacksRemaining = AttributeKey<Int>(resetOnDeath = true)
    private val cooldown = TimerKey("rapid_strike_cooldown")

    fun activate(player: Player) {
        if (player.isDead() || !player.lock.canItemInteract()) return
        val tickMillis = player.world.gameContext.cycleTime
        if (player.timers.has(cooldown)) {
            val secondsLeft = (player.timers[cooldown] * tickMillis + 999) / 1000
            player.message("Rapid Strike is ready in ${secondsLeft}s.")
            return
        }

        player.attr[attacksRemaining] = ATTACKS
        player.timers[cooldown] = (COOLDOWN_MILLIS + tickMillis - 1) / tickMillis
        player.timers.remove(ATTACK_DELAY)
        player.message("Rapid Strike is active for your next $ATTACKS attacks.")
    }

    fun attackDelay(player: Player): Int {
        val remaining = player.attr[attacksRemaining] ?: return CombatConfigs.getAttackDelay(player)
        if (remaining > 1) {
            player.attr[attacksRemaining] = remaining - 1
            return 1
        }

        player.attr.remove(attacksRemaining)
        player.message("Rapid Strike has worn off.")
        return CombatConfigs.getAttackDelay(player)
    }
}
