package org.alter.plugins.content.interfaces.quest

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.entity.Player

object ObjectiveTracker {
    // Revision 228 varps without client scripts or varbits.
    private const val OBJECTIVE_VARP = 4647
    private const val COUNTS_VARP = 4612
    private const val MARKER = 0x52000000
    private const val MAX_VALUE = 0xFFFF

    enum class Kind(val code: Int) {
        KILLS(1),
        LOOT(2),
    }

    // The quest owns progress and decides which kills or loot qualify.
    fun show(player: Player, kind: Kind, targetId: Int, progress: Int, required: Int) {
        require(targetId in 0..MAX_VALUE && required in 1..MAX_VALUE && progress in 0..required)
        player.write(
            VarpLarge(COUNTS_VARP, (required shl 16) or progress),
            VarpLarge(OBJECTIVE_VARP, MARKER or (kind.code shl 16) or targetId),
        )
    }

    fun hide(player: Player) {
        player.write(VarpLarge(OBJECTIVE_VARP, 0))
    }
}
