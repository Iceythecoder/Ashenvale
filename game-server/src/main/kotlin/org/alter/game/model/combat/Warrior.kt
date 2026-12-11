package org.alter.game.model.combat

import org.alter.game.model.skill.SkillSet

object Warrior {
    const val CLASS_NAME = "Warrior"
    const val MAXED_COMBAT_DISPLAY_LEVEL = 60

    private val combatSkills = intArrayOf(
        SkillSet.ATTACK, SkillSet.STRENGTH, SkillSet.DEFENCE, SkillSet.HITPOINTS, SkillSet.PRAYER,
    )

    fun canTrain(skill: Int): Boolean = skill != SkillSet.RANGED && skill != SkillSet.MAGIC

    fun xpMultiplier(skill: Int): Double =
        if (skill == SkillSet.ATTACK || skill == SkillSet.STRENGTH) 2.0 else 1.0

    fun hasMaxedCombatSkills(skills: SkillSet): Boolean =
        combatSkills.all { skills.getBaseLevel(it) == SkillSet.MAX_LVL }
}
