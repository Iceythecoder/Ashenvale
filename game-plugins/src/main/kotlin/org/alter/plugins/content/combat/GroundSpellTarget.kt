package org.alter.plugins.content.combat

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.api.ext.message
import org.alter.game.model.Tile
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.GROUND_TARGET_ATTR
import org.alter.game.model.collision.rayCast
import org.alter.game.model.entity.Player
import org.alter.game.model.timer.TimerKey

internal object GroundSpellTarget {
    private const val VARP = 4649
    private const val MARKER = 0x4D000000
    private val selected = AttributeKey<Int>(resetOnDeath = true)
    val timeout = TimerKey(resetOnDeath = true)

    fun select(player: Player, id: Int, range: Int, valid: () -> Boolean, radius: Int = 2, cast: (Tile) -> Unit) {
        if (player.attr[selected] == id) {
            cancel(player)
            return
        }
        val instance = player.world.instanceAllocator.getMap(player.tile)
        player.attr[selected] = id
        player.attr[GROUND_TARGET_ATTR] = { tile ->
            if (!valid() || player.world.instanceAllocator.getMap(player.tile) !== instance) {
                cancel(player)
            } else if (!player.tile.isWithinRadius(tile, range) || player.world.instanceAllocator.getMap(tile) !== instance ||
                (tile != player.tile && !player.world.lineValidator.rayCast(player.tile, tile, projectile = true))
            ) {
                player.message("Choose a visible tile within $range tiles.")
            } else {
                cancel(player)
                cast(tile)
            }
            true
        }
        player.timers[timeout] = 15
        player.write(VarpLarge(VARP, MARKER or id or (range shl 8) or (radius shl 16)))
        player.message("Click a tile to target this spell. Activate the sigil again to cancel.")
    }

    fun cancel(player: Player, clearTimeout: Boolean = true) {
        player.attr.remove(selected)
        player.attr.remove(GROUND_TARGET_ATTR)
        if (clearTimeout) player.timers.remove(timeout)
        player.write(VarpLarge(VARP, MARKER))
    }
}
