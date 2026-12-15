package org.alter.plugins.content.interfaces.quest

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player

object ObjectiveTracker {
    // Revision 228 varps without client scripts or varbits.
    private const val OBJECTIVE_VARP = 4647
    private const val COUNTS_VARP = 4612
    private const val SECOND_OBJECTIVE_VARP = 4610
    private const val SECOND_COUNTS_VARP = 4606
    private const val MARKER = 0x52000000
    private const val MAX_VALUE = 0xFFFF
    private val priorityActive = AttributeKey<Boolean>()

    enum class Kind(val code: Int) {
        KILLS(1),
        LOOT(2),
    }

    data class Objective(val kind: Kind, val targetId: Int, val progress: Int, val required: Int) {
        init {
            require(targetId in 0..MAX_VALUE && required in 1..MAX_VALUE && progress in 0..required)
        }

        fun descriptor(): Int = MARKER or (kind.code shl 16) or targetId

        fun counts(): Int = (required shl 16) or progress
    }

    // The quest owns progress and decides which kills or loot qualify.
    fun show(player: Player, kind: Kind, targetId: Int, progress: Int, required: Int, priority: Boolean = false) {
        if (!priority && player.attr[priorityActive] == true) return
        if (priority) player.attr[priorityActive] = true
        val objective = Objective(kind, targetId, progress, required)
        player.write(
            VarpLarge(SECOND_OBJECTIVE_VARP, 0),
            VarpLarge(COUNTS_VARP, objective.counts()),
            VarpLarge(OBJECTIVE_VARP, objective.descriptor()),
        )
    }

    fun showPair(player: Player, first: Objective, second: Objective, priority: Boolean = false) {
        if (!priority && player.attr[priorityActive] == true) return
        if (priority) player.attr[priorityActive] = true
        player.write(
            VarpLarge(COUNTS_VARP, first.counts()),
            VarpLarge(SECOND_COUNTS_VARP, second.counts()),
            VarpLarge(OBJECTIVE_VARP, first.descriptor()),
            VarpLarge(SECOND_OBJECTIVE_VARP, second.descriptor()),
        )
    }

    fun hide(player: Player) {
        if (player.attr[priorityActive] == true) return
        player.write(VarpLarge(OBJECTIVE_VARP, 0))
    }

    fun clearPriority(player: Player) {
        player.attr.remove(priorityActive)
        hide(player)
    }
}
