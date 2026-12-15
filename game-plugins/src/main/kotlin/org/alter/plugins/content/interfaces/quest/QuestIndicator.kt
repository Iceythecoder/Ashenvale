package org.alter.plugins.content.interfaces.quest

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.entity.Player

object QuestIndicator {
    // Revision 228 reserves no client behavior or varbits on this varp.
    private const val VARP = 4658
    private const val MARKER = 0x51000000

    enum class Status(val code: Int) {
        HIDDEN(0),
        AVAILABLE(1),
        READY(2),
    }

    fun update(player: Player, npcId: Int, status: Status) {
        val target = if (status == Status.HIDDEN) null else player.world.npcs.firstOrNull { it.id == npcId }
        val value = if (target == null) 0 else MARKER or (target.index shl 2) or status.code
        player.write(VarpLarge(VARP, value))
    }
}
