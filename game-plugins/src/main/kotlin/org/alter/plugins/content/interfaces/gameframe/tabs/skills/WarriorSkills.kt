package org.alter.plugins.content.interfaces.gameframe.tabs.skills

import net.rsprot.protocol.game.outgoing.interfaces.IfSetPosition
import org.alter.api.InterfaceDestination
import org.alter.api.ext.setComponentHidden
import org.alter.game.model.entity.Player
import org.alter.plugins.content.interfaces.skillguides.SkillGuide

fun Player.refreshClassSkillsTab() {
    val skills = InterfaceDestination.SKILLS.interfaceId
    val warrior = isWarrior
    setComponentHidden(skills, SkillGuide.RANGED.child, warrior)
    setComponentHidden(skills, SkillGuide.MAGIC.child, warrior)

    // Close the gaps for Warriors, or restore the revision 228 positions.
    write(IfSetPosition(skills, SkillGuide.PRAYER.child, x = 1, y = if (warrior) 97 else 129))
    write(IfSetPosition(skills, SkillGuide.RUNECRAFTING.child, x = 1, y = if (warrior) 129 else 193))
    write(IfSetPosition(skills, SkillGuide.CONSTRUCTION.child, x = 1, y = if (warrior) 161 else 225))
}
