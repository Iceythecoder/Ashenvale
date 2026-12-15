package org.alter.plugins.content.combat

import dev.openrune.cache.tools.FeralFighterEffects
import org.alter.api.HitType
import org.alter.api.ext.hit
import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import kotlin.math.roundToInt

internal object VampyricBleed {
    private const val HITS = 6
    private const val DURATION_MILLIS = 5_000
    private val lastStrike = AttributeKey<Strike>(resetOnDeath = true)
    private val activeBleed = AttributeKey<Strike>(resetOnDeath = true)
    private val cooldown = SigilCooldowns.vampyricBleed

    class Strike(val target: Pawn) {
        var damage = 0
    }

    fun beginRapidStrike(player: Player, target: Pawn): Strike =
        Strike(target).also { player.attr[lastStrike] = it }

    fun reset(player: Player) {
        player.attr.remove(lastStrike)
        player.attr.remove(activeBleed)
        SigilCooldowns.reset(player, cooldown)
    }

    fun activate(player: Player) {
        if (player.isDead() || !player.lock.canItemInteract()) return
        if (!player.isWarrior) {
            player.message("Only Warriors can use Vampyric Bleed.")
            return
        }
        val tickMillis = player.world.gameContext.cycleTime
        if (player.timers.has(cooldown)) {
            val secondsLeft = (player.timers[cooldown] * tickMillis + 999) / 1000
            player.message("Vampyric Bleed is ready in ${secondsLeft}s.")
            return
        }
        val strike = player.attr[lastStrike]
        if (strike == null || strike.damage <= 0) {
            player.message("Land a Rapid Strike before using Vampyric Bleed.")
            return
        }
        if (player.attr[activeBleed] != null) {
            player.message("Vampyric Bleed is already active.")
            return
        }
        val target = player.getCombatTarget()?.takeUnless { it.isDead() } ?: strike.target
        if (!canBleed(player, target)) {
            player.message("Choose a target for Vampyric Bleed.")
            return
        }

        player.attr.remove(lastStrike)
        player.attr[activeBleed] = strike
        SigilCooldowns.start(player, cooldown, RapidStrike.COOLDOWN_MILLIS)
        player.graphic(FeralFighterEffects.WARRIOR)
        NormalNpcCombat.recordAttack(player, target)

        val total = strike.damage
        val activationCycle = player.world.currentCycle
        player.world.queue {
            var elapsedTicks = 0
            for (hitNumber in 1..HITS) {
                val dueTick = (DURATION_MILLIS.toDouble() * hitNumber / (HITS * tickMillis))
                    .roundToInt().coerceAtLeast(elapsedTicks + 1)
                wait { Math.floorMod(player.world.currentCycle - activationCycle, Int.MAX_VALUE) >= dueTick }
                elapsedTicks = dueTick
                if (player.attr[activeBleed] !== strike || !canBleed(player, target)) break

                val damage = total / HITS + if (hitNumber <= total % HITS) 1 else 0
                target.hit(damage, HitType.BURN, attackersIndex = player.index).addAction {
                    target.damageMap.add(player, hitmarks.single().damage)
                    if (hitNumber == 1) WarriorImpact.show(target, bleed = true)
                }
            }
            if (player.attr[activeBleed] === strike) player.attr.remove(activeBleed)
        }
    }

    private fun canBleed(player: Player, target: Pawn): Boolean =
        player.isWarrior && player.tile.height == target.tile.height &&
            Combat.canEngage(player, target) && NormalNpcCombat.canTarget(player, target)
}
