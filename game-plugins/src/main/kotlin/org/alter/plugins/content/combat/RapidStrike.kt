package org.alter.plugins.content.combat

import dev.openrune.cache.tools.FeralFighterEffects
import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.api.cfg.Animation
import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.timer.ATTACK_DELAY
import org.alter.plugins.content.areas.lumbridge.npcs.ThosePeskyGoblins
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import org.alter.plugins.content.combat.strategy.MeleeCombatStrategy

internal object RapidStrike {
    private const val ATTACKS = 5
    const val COOLDOWN_MILLIS = 30_000
    // Revision 228 varps with no varbits or client-side config types.
    private const val ROLLS_VARP = 4630
    private const val ANIMATION_VARP = 4635
    private const val TARGET_VARP = 4636
    private val armed = AttributeKey<Boolean>(resetOnDeath = true)
    private val cooldown = SigilCooldowns.rapidStrike

    fun activate(player: Player) {
        if (player.isDead() || !player.lock.canItemInteract()) return
        if (!ThosePeskyGoblins.hasUnlockedRapidStrike(player)) {
            player.message("Complete Those pesky goblins! or enter the Lumbridge instance as a Warrior to unlock Rapid Strike.")
            return
        }
        val tickMillis = player.world.gameContext.cycleTime
        if (player.timers.has(cooldown)) {
            val secondsLeft = (player.timers[cooldown] * tickMillis + 999) / 1000
            player.message("Rapid Strike is ready in ${secondsLeft}s.")
            return
        }

        player.attr[armed] = true
        SigilCooldowns.start(player, cooldown, COOLDOWN_MILLIS)
        player.timers.remove(ATTACK_DELAY)
        player.message("Rapid Strike is ready for your next melee attack.")
    }

    fun reset(player: Player) {
        player.attr.remove(armed)
        SigilCooldowns.reset(player, cooldown)
        VampyricBleed.reset(player)
        OffensiveCharge.reset(player)
    }

    fun burst(player: Player, target: Pawn): Boolean {
        if (player.attr[armed] != true || !ThosePeskyGoblins.hasUnlockedRapidStrike(player)) return false
        player.attr.remove(armed)
        val animation = Animation.DARKLIGHT_SPECIAL
        player.animate(animation)
        player.graphic(FeralFighterEffects.WARRIOR)
        val maxHit = MeleeCombatFormula.getMaxHit(player, target)
        val minHit = (maxHit + 3) / 4
        val bonus = MeleeCombatStrategy.weaponDamageBonus(player, target)
        val strike = VampyricBleed.beginRapidStrike(player, target)
        val rolls = IntArray(ATTACKS)
        for (index in rolls.indices) {
            rolls[index] = player.dealHit(
                target = target,
                maxHit = maxHit,
                landHit = true,
                delay = 1,
                damageBonusPercent = bonus,
                minHit = minHit,
                onHit = {
                    strike.damage += it.hit.hitmarks.single().damage
                    if (index == 0) {
                        showRolls(player, target, animation, rolls)
                        WarriorImpact.show(target)
                    }
                },
            ).hit.also { it.showHitsplats = false }.hitmarks.single().damage
        }
        return true
    }

    private fun showRolls(player: Player, target: Pawn, animation: Int, rolls: IntArray) {
        // The RuneLite overlay shows all five rolls at once.
        val targetType = if (target is Npc) 0x8000 else 0
        val marker = 0x54000000 or ((player.world.currentCycle and 0xFF) shl 16) or targetType or target.index
        val packets = Array((rolls.size + 1) / 2) { i ->
            val low = rolls[i * 2] and 0xFFFF
            val high = rolls.getOrElse(i * 2 + 1) { 0 }
            VarpLarge(ROLLS_VARP + i, low or (high shl 16))
        }
        player.write(*packets, VarpLarge(ANIMATION_VARP, animation), VarpLarge(TARGET_VARP, marker))
    }
}
