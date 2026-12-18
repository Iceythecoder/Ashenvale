package org.alter.plugins.content.combat

import dev.openrune.cache.tools.FeralFighterEffects
import org.alter.api.ext.message
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.entity.Player
import org.alter.plugins.content.areas.lumbridge.npcs.ThosePeskyGoblins

internal enum class ArcaneSigil(val className: String, val item: String, val title: String, val effect: Int) {
    MAGE("Mage", "item.arcane_destruction", "Arcane destruction", FeralFighterEffects.MAGE),
    PRIEST("Priest", "item.divine_flash_heal", "Divine flash heal", FeralFighterEffects.PRIEST);

    fun activate(player: Player) {
        if (player.isDead() || !player.lock.canItemInteract()) return
        if (forPlayer(player) != this || !isUnlocked(player)) {
            player.message("Complete Those pesky goblins! as a $className to unlock $title.")
            return
        }
        if (player.attr[armed] != null || player.timers.has(cooldown)) {
            player.message("$title is already armed or recharging.")
            return
        }
        player.attr[armed] = this
        player.message("$title is ready for your next magic attack.")
    }

    private fun isUnlocked(player: Player): Boolean =
        ThosePeskyGoblins.isComplete(player) || (this == PRIEST && player.attr[priestTestAccess] == true)

    companion object {
        val priestTestAccess = AttributeKey<Boolean>("manor_priest_test_access")
        private val armed = AttributeKey<ArcaneSigil>(resetOnDeath = true)
        private val cooldown = SigilCooldowns.arcane

        fun forPlayer(player: Player): ArcaneSigil? = entries.firstOrNull { it.className == player.attr[STARTER_CLASS_ATTR] }

        fun consume(player: Player): ArcaneSigil? {
            val sigil = player.attr[armed] ?: return null
            player.attr.remove(armed)
            if (sigil != forPlayer(player) || !sigil.isUnlocked(player)) return null
            SigilCooldowns.start(player, cooldown, 30_000)
            return sigil
        }

        fun reset(player: Player) {
            player.attr.remove(priestTestAccess)
            player.attr.remove(armed)
            SigilCooldowns.reset(player, cooldown)
        }
    }
}
