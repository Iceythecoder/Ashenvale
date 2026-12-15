package org.alter.plugins.content.interfaces.gameframe.tabs.skills

import net.rsprot.protocol.game.outgoing.interfaces.IfSetPosition
import org.alter.api.InterfaceDestination
import org.alter.api.Skills
import org.alter.api.ext.setComponentHidden
import org.alter.game.model.entity.Player
import org.alter.plugins.content.interfaces.skillguides.SkillGuide

private val leftColumn = listOf(
    SkillGuide.ATTACK to Skills.ATTACK,
    SkillGuide.STRENGTH to Skills.STRENGTH,
    SkillGuide.DEFENCE to Skills.DEFENCE,
    SkillGuide.RANGED to Skills.RANGED,
    SkillGuide.PRAYER to Skills.PRAYER,
    SkillGuide.MAGIC to Skills.MAGIC,
    SkillGuide.RUNECRAFTING to Skills.RUNECRAFTING,
    SkillGuide.CONSTRUCTION to Skills.CONSTRUCTION,
)

fun Player.refreshClassSkillsTab() {
    val skills = InterfaceDestination.SKILLS.interfaceId
    var y = 1
    for ((guide, skill) in leftColumn) {
        val visible = canTrainSkill(skill)
        setComponentHidden(skills, guide.child, !visible)
        if (visible) {
            write(IfSetPosition(skills, guide.child, x = 1, y = y))
            y += 32
        }
    }
}
