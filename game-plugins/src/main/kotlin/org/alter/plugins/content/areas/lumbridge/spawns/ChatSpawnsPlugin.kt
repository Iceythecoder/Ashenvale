package org.alter.plugins.content.areas.lumbridge.spawns

import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository


class ChatSpawnsPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        // Will slowly remove stuff from here and move it to the respective NPC plugins

        // Outside
        spawnNpc("npc.ironman_tutor", 3229, 3228, 0, 1)

        // Castle - outside
        spawnNpc("npc.lumbridge_guide", 3222, 3216, 0, 0, Direction.NORTH)
        spawnNpc("npc.perdu", 3230, 3215, 0, 10, Direction.SOUTH)

        // Castle - inside
        spawnNpc("npc.banker_2897", 3209, 3222, 2, 0, Direction.SOUTH)

        // Tutors
        spawnNpc("npc.melee_combat_tutor", x = 3217, z = 3222, direction = Direction.EAST)
        spawnNpc("npc.ranged_combat_tutor", x = 3217, z = 3223, direction = Direction.EAST)
        spawnNpc("npc.magic_combat_tutor", x = 3217, z = 3224, direction = Direction.EAST)
        spawnNpc("npc.woodsman_tutor", 3228, 3246, 0, 1)
        spawnNpc("npc.smithing_apprentice", 3228, 3254, 0, 1)

        spawnNpc("npc.count_check", 3238, 3199, 0, 0, Direction.EAST)
        spawnNpc("npc.nigel_8391", 3243, 3201, 0, 3, Direction.WEST)
    }
}
