package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.entity.Player
import org.alter.rscm.RSCM.getRSCM

internal const val MELEE_QUEST_TUTOR = "npc.melee_combat_tutor"
internal const val MAGIC_QUEST_TUTOR = "npc.magic_combat_tutor"

internal val Player.lumbridgeQuestTutor: String?
    get() = when (attr[STARTER_CLASS_ATTR]) {
        "Warrior" -> MELEE_QUEST_TUTOR
        "Mage", "Priest" -> MAGIC_QUEST_TUTOR
        else -> null
    }

internal val Player.hasLumbridgeQuestPath: Boolean
    get() = lumbridgeQuestTutor != null

internal fun Player.lumbridgeQuestTutorId(): Int = getRSCM(lumbridgeQuestTutor ?: MELEE_QUEST_TUTOR)
