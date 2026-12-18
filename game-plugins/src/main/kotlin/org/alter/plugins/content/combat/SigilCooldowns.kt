package org.alter.plugins.content.combat

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.model.timer.TimerKey

internal object SigilCooldowns {
    val rapidStrike = TimerKey("rapid_strike_cooldown")
    val vampyricBleed = TimerKey("vampyric_bleed_cooldown")
    val arcane = TimerKey("arcane_sigil_cooldown")
    val offensiveCharge = TimerKey("offensive_charge_cooldown")
    val inventoryRefresh = TimerKey()
    private val lastSent = AttributeKey<Int>()
    private val lastMageSent = AttributeKey<Int>()
    private val lastPriestSent = AttributeKey<Int>()

    // Revision 228 varp reserved for the Alter inventory cooldown overlay.
    private const val INVENTORY_VARP = 4646
    private const val MAGE_VARP = 4648
    private const val PRIEST_VARP = 4652
    private const val MARKER = 0x5A000000
    private const val SECONDS_BITS = 6
    private const val MAX_DISPLAY_SECONDS = (1 shl SECONDS_BITS) - 1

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
        val chargeSeconds = secondsLeft(player, offensiveCharge)
        val seconds = rapidSeconds or (bleedSeconds shl SECONDS_BITS) or
            (arcaneSeconds shl (2 * SECONDS_BITS)) or (chargeSeconds shl (3 * SECONDS_BITS))
        if (seconds != player.attr[lastSent]) {
            player.attr[lastSent] = seconds
            player.write(VarpLarge(INVENTORY_VARP, MARKER or seconds))
        }
        val mage = MageAreaAbilities.entries.foldIndexed(0) { index, packed, ability ->
            packed or (secondsLeft(player, ability.cooldown) shl (index * SECONDS_BITS))
        }
        if (mage != player.attr[lastMageSent]) {
            player.attr[lastMageSent] = mage
            player.write(VarpLarge(MAGE_VARP, MARKER or mage))
        }
        val priest = PriestAreaAbilities.entries.foldIndexed(0) { index, packed, ability ->
            packed or (secondsLeft(player, ability.cooldown) shl (index * SECONDS_BITS))
        }
        if (priest != player.attr[lastPriestSent]) {
            player.attr[lastPriestSent] = priest
            player.write(VarpLarge(PRIEST_VARP, MARKER or priest))
        }
        if (seconds != 0 || mage != 0 || priest != 0) player.timers[inventoryRefresh] = 1
    }

    fun secondsLeft(player: Player, key: TimerKey): Int {
        if (!player.timers.has(key)) return 0
        val millis = player.timers[key] * player.world.gameContext.cycleTime
        return ((millis + 999) / 1000).coerceAtMost(MAX_DISPLAY_SECONDS)
    }
}
