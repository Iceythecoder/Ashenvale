package org.alter.plugins.content.combat

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player

internal object WarriorImpact {
    private const val IMPACT_VARP = 4643
    private const val WARRIOR_MARKER = 0x57000000
    private const val MAGE_MARKER = 0x58000000
    private const val PRIEST_MARKER = 0x59000000
    private val sequence = AttributeKey<Int>()

    fun show(target: Pawn, bleed: Boolean = false) {
        if (target !is Npc) return
        if (bleed && !target.isDead() && target.previouslySetAnim == -1) {
            target.animate(CombatConfigs.getBlockAnimation(target))
        }
        broadcast(target, WARRIOR_MARKER)
    }

    fun showCaster(target: Pawn, sigil: ArcaneSigil) {
        if (target !is Npc) return
        broadcast(target, if (sigil == ArcaneSigil.PRIEST) PRIEST_MARKER else MAGE_MARKER)
    }

    private fun broadcast(target: Npc, marker: Int) {
        target.world.players.forEach { viewer ->
            val distance = if (viewer.hasLargeViewport()) Player.LARGE_VIEW_DISTANCE else Player.NORMAL_VIEW_DISTANCE
            if (viewer.tile.height != target.tile.height || !viewer.tile.isWithinRadius(target.tile, distance)) return@forEach
            val next = ((viewer.attr[sequence] ?: 0) + 1) and 0xFF
            viewer.attr[sequence] = next
            viewer.write(VarpLarge(IMPACT_VARP, marker or (next shl 16) or target.index))
        }
    }
}
