package org.alter.plugins.content.interfaces.attack

import org.alter.api.EquipmentType
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.Spellbook
import org.alter.api.WeaponType
import org.alter.api.ext.InterfaceEvent
import org.alter.api.ext.getEquipment
import org.alter.api.ext.getSpellbook
import org.alter.api.ext.getVarbit
import org.alter.api.ext.getVarp
import org.alter.api.ext.message
import org.alter.api.ext.openInterface
import org.alter.api.ext.setInterfaceEvents
import org.alter.api.ext.setVarbit
import org.alter.api.ext.setVarp
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.strategy.magic.CombatSpell
import org.alter.plugins.content.magic.MagicSpells

internal object StaffAutocast {
    const val INTERFACE = 201
    const val SPELLS_COMPONENT = 1
    private const val LAYOUT_VARP = 664
    private const val SPELL_STYLE = 4
    private val selection = AttributeKey<Selection>()
    private val spellsById = CombatSpell.values.associateBy { it.autoCastId }
    private val ancientOnlyStaffs = setOf(4675, 27624, 27676, 27679, 27785, 27788)
    private val ancientStaffs = ancientOnlyStaffs + setOf(
        6914, 11791, 12904, 21006, 22296, 24144, 24422, 31049,
    )

    private data class Selection(val weapon: Int, val book: Spellbook, val defensive: Boolean)

    fun open(player: Player, defensive: Boolean) {
        val weapon = player.getEquipment(EquipmentType.WEAPON)
        val book = player.getSpellbook()
        if (weapon == null || weapon.getDef().weaponType != WeaponType.MAGIC_STAFF.id || !supportsBook(weapon.id, book)) {
            player.message("Your equipped weapon cannot autocast spells from this spellbook.")
            return
        }
        player.attr[selection] = Selection(weapon.id, book, defensive)
        // The native menu uses layout -1 for elemental spells and 4675 for Ancient Magicks.
        player.setVarp(LAYOUT_VARP, if (book == Spellbook.ANCIENTS) 4675 else -1)
        player.openInterface(INTERFACE, InterfaceDestination.ATTACK)
        player.setInterfaceEvents(INTERFACE, SPELLS_COMPONENT, 0..58, InterfaceEvent.ClickOp1)
    }

    fun select(player: Player, id: Int) {
        val menu = player.attr[selection] ?: return
        if (!player.interfaces.isVisible(INTERFACE)) return
        val weapon = player.getEquipment(EquipmentType.WEAPON)
        if (id == 0 || weapon?.id != menu.weapon || player.getSpellbook() != menu.book) {
            close(player)
            return
        }

        val spell = spellsById[id] ?: return
        val metadata = MagicSpells.getMetadata(spell.id) ?: return
        if (metadata.spellbook != menu.book.id) return
        if (player.getSkills().getBaseLevel(Skills.MAGIC) < metadata.lvl) {
            player.message("You need a Magic level of ${metadata.lvl} to autocast ${metadata.name}.")
            return
        }

        Combat.reset(player)
        player.attr.remove(Combat.CASTING_SPELL)
        player.attr.remove(Combat.MANUAL_CAST)
        player.setVarbit(Combat.SELECTED_AUTOCAST_VARBIT, id)
        player.setVarbit(Combat.DEFENSIVE_MAGIC_CAST_VARBIT, if (menu.defensive) 1 else 0)
        player.setVarp(AttackTab.ATTACK_STYLE_VARP, SPELL_STYLE)
        close(player)
    }

    fun selectedSpell(player: Player): CombatSpell? {
        val id = player.getVarbit(Combat.SELECTED_AUTOCAST_VARBIT)
        if (id == 0) return null
        val spell = spellsById[id]
        val weapon = player.getEquipment(EquipmentType.WEAPON)
        val book = player.getSpellbook()
        if (spell == null || weapon == null || weapon.getDef().weaponType != WeaponType.MAGIC_STAFF.id ||
            !supportsBook(weapon.id, book) || MagicSpells.getMetadata(spell.id)?.spellbook != book.id
        ) {
            clear(player)
            return null
        }
        return spell
    }

    fun clear(player: Player) {
        val hadAutocast = player.getVarbit(Combat.SELECTED_AUTOCAST_VARBIT) != 0
        if (hadAutocast) {
            player.setVarbit(Combat.SELECTED_AUTOCAST_VARBIT, 0)
            player.setVarbit(Combat.DEFENSIVE_MAGIC_CAST_VARBIT, 0)
            if (!player.attr.has(Combat.MANUAL_CAST)) player.attr.remove(Combat.CASTING_SPELL)
            if (player.getVarp(AttackTab.ATTACK_STYLE_VARP) == SPELL_STYLE) player.setVarp(AttackTab.ATTACK_STYLE_VARP, 0)
        }
        close(player)
    }

    private fun close(player: Player) {
        player.attr.remove(selection)
        if (player.interfaces.isVisible(INTERFACE)) {
            player.openInterface(InterfaceDestination.ATTACK)
        }
    }

    private fun supportsBook(weapon: Int, book: Spellbook): Boolean =
        when (book) {
            Spellbook.NORMAL -> weapon !in ancientOnlyStaffs
            Spellbook.ANCIENTS -> weapon in ancientStaffs
            else -> false
        }
}
