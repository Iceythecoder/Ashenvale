package org.alter.plugins.content.combat

/** Normal NPC List. These variants step out from beneath their combat opponent. */
internal object NormalNpcList {
    private val chickens = setOf(1173, 1174, 2803, 2804, 2805, 2806)
    private val cattle = (2790..2795).toSet() + 2801
    private val goblins = (655..668).toSet() + (2245..2249) + (2484..2489) +
        (3028..3048) + (3051..3054) + (3073..3076) + setOf(674, 677, 678)
    private val townspeople = (3106..3113).toSet() + setOf(3014, 3015)
    private val ids = chickens + cattle + goblins + townspeople

    operator fun contains(npcId: Int): Boolean = npcId in ids
}
