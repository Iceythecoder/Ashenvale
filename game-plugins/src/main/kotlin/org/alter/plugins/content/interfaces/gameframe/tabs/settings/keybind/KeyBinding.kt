package org.alter.plugins.content.interfaces.keybind

import org.alter.api.ext.getVarbit
import org.alter.api.ext.setVarbit
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player

/**
 * @author Tom <rspsmods@gmail.com>
 */
object KeyBinding {
    const val FOCUSED_HOTKEY_VARBIT = 4690
    const val ESC_CLOSES_INTERFACES = 4681
    private val savedBindings = AttributeKey<String>("interface_keybinds")

    fun initialize(player: Player) {
        val saved = player.attr[savedBindings]?.split(',')?.map { it.toIntOrNull() }
        when {
            saved?.size == Hotkey.values.size && saved.all { it != null && it in 0..13 } ->
                Hotkey.values.forEachIndexed { index, hotkey -> player.setVarbit(hotkey.varbit, checkNotNull(saved[index])) }
            Hotkey.values.none { player.getVarbit(it.varbit) != 0 } -> restoreDefaults(player)
            else -> remember(player)
        }
    }

    fun restoreDefaults(player: Player) {
        Hotkey.values.forEach { player.setVarbit(it.varbit, it.defaultValue) }
        remember(player)
    }

    private fun remember(player: Player) {
        player.attr[savedBindings] = Hotkey.values.joinToString(",") { player.getVarbit(it.varbit).toString() }
    }

    private fun disableAny(
        p: Player,
        hotkeyValue: Int,
    ) {
        Hotkey.values.forEach { hotkey ->
            if (p.getVarbit(hotkey.varbit) == hotkeyValue) {
                p.setVarbit(hotkey.varbit, 0)
            }
        }
    }

    fun set(
        p: Player,
        hotkey: Hotkey,
        hotkeyValue: Int,
    ) {
        if (hotkeyValue !in 0..13) return
        if (hotkeyValue != 0) disableAny(p, hotkeyValue)
        p.setVarbit(hotkey.varbit, hotkeyValue)
        remember(p)
    }
}
