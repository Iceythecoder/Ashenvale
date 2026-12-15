package org.alter.plugins.content.combat

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.model.timer.TimerKey

internal object SigilCooldowns {
    val rapidStrike = TimerKey("rapid_strike_cooldown")
    val vampyricBleed = TimerKey("vampyric_bleed_cooldown")
    val arcane = TimerKey("arcane_sigil_cooldown")
    val inventoryRefresh = TimerKey()
    private val lastSent = AttributeKey<Int>()

    // Revision 228 varp reserved for the Alter inventory cooldown overlay.
    private const val INVENTORY_VARP = 4646
    private const val MARKER = 0x56000000
    private const val SECONDS_BITS = 8

    fun start(player: Player, key: TimerKey, millis: Int) {
        val tick = player.world.gameContext.cycleTime
        player.timers[key] = (millis + tick - 1) / tick
        sync(player)
    }

    fun reset(player: Player, key: TimerKey) {
        player.timers.remove(key)
        sync(player)
    }

    fun sync(player: Player) {
        val rapidSeconds = secondsLeft(player, rapidStrike)
        val bleedSeconds = secondsLeft(player, vampyricBleed)
        val arcaneSeconds = secondsLeft(player, arcane)
        val seconds = rapidSeconds or (bleedSeconds shl SECONDS_BITS) or (arcaneSeconds shl (2 * SECONDS_BITS))
        if (seconds != player.attr[lastSent]) {
            player.attr[lastSent] = seconds
            player.write(VarpLarge(INVENTORY_VARP, MARKER or seconds))
        }
        if (seconds != 0) player.timers[inventoryRefresh] = 1
    }

    private fun secondsLeft(player: Player, key: TimerKey): Int {
        if (!player.timers.has(key)) return 0
        val millis = player.timers[key] * player.world.gameContext.cycleTime
        return ((millis + 999) / 1000).coerceAtMost(255)
    }
}
