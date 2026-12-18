package org.alter.plugins.content.combat

import dev.openrune.cache.tools.DraynorVyrewatchPacking
import org.alter.rscm.RSCM.getRSCM

/** Normal NPC List. These variants step out from beneath their combat opponent. */
internal object NormalNpcList {
    private val chickens = setOf(1173, 1174, 2803, 2804, 2805, 2806)
    private val cattle = (2790..2795).toSet() + setOf(2801, 5842, 6401, 10598)
    private val goblins = (655..668).toSet() + (2245..2249) + (2484..2489) +
        (3028..3048) + (3051..3054) + (3073..3076) + setOf(674, 677, 678, getRSCM("npc.goblin_king"))
    private val townspeople = (3106..3113).toSet() + setOf(3014, 3015)
    private val juvenileVampyres = setOf(3692, 3693, 3696, 3697, 8326, 8327) + (4436..4439) + (9731..9734)
    private val feralVampyres = setOf(3137, 3234, 3237, 3239, 3707, 3708, 4431, 5640, 5641, 5642, 8678)
    private val ids = chickens + cattle + goblins + townspeople + juvenileVampyres + feralVampyres +
        setOf(DraynorVyrewatchPacking.SCOUT, DraynorVyrewatchPacking.RAMPAGER, DraynorVyrewatchPacking.TANK)

    operator fun contains(npcId: Int): Boolean = npcId in ids
    fun usesHumanPanic(npcId: Int): Boolean = npcId in townspeople
}
