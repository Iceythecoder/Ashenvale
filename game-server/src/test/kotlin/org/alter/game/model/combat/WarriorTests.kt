package org.alter.game.model.combat

import org.alter.game.model.skill.SkillSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WarriorTests {
    @Test
    fun `only attack and strength receive double experience`() {
        for (skill in 0 until SkillSet.DEFAULT_SKILL_COUNT) {
            val expected = if (skill == SkillSet.ATTACK || skill == SkillSet.STRENGTH) 2.0 else 1.0
            assertEquals(expected, Warrior.xpMultiplier(skill))
        }
    }

    @Test
    fun `only ranged and magic training are blocked`() {
        val blocked = (0 until SkillSet.DEFAULT_SKILL_COUNT).filterNot(Warrior::canTrain)
        assertEquals(listOf(SkillSet.RANGED, SkillSet.MAGIC), blocked)
    }

    @Test
    fun `maxed warrior requires base level 99 in all five combat skills`() {
        val skills = SkillSet(SkillSet.DEFAULT_SKILL_COUNT)
        for (skill in listOf(SkillSet.ATTACK, SkillSet.STRENGTH, SkillSet.DEFENCE, SkillSet.HITPOINTS)) {
            skills.setBaseLevel(skill, 99)
        }
        skills.setBaseLevel(SkillSet.PRAYER, 98)
        skills.setCurrentLevel(SkillSet.PRAYER, 99)
        assertFalse(Warrior.hasMaxedCombatSkills(skills))

        skills.setBaseLevel(SkillSet.PRAYER, 99)
        skills.setCurrentLevel(SkillSet.PRAYER, 0)
        assertTrue(Warrior.hasMaxedCombatSkills(skills))
    }
}
