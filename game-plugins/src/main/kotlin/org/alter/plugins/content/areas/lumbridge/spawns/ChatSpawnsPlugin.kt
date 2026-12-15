package org.alter.plugins.content.areas.lumbridge.spawns

import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.Tile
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

        CourtyardNpc.entries.forEach { resident ->
            spawnNpc(resident.npc, resident.tile, resident.walkRadius, resident.direction)
        }

        // Castle - outside
        spawnNpc("npc.perdu", 3230, 3215, 0, 10, Direction.SOUTH)

        // Castle - inside
        spawnNpc("npc.banker_2897", 3209, 3222, 2, 0, Direction.SOUTH)

        // Tutors
        spawnNpc("npc.woodsman_tutor", 3228, 3246, 0, 1)
        spawnNpc("npc.smithing_apprentice", 3228, 3254, 0, 1)

        spawnNpc("npc.count_check", 3238, 3199, 0, 0, Direction.EAST)
        spawnNpc("npc.nigel_8391", 3243, 3201, 0, 3, Direction.WEST)
    }
}

internal enum class CourtyardNpc(val npc: String, val tile: Tile, val direction: Direction, val walkRadius: Int = 0) {
    IRONMAN_TUTOR("npc.ironman_tutor", Tile(3229, 3228), Direction.SOUTH, walkRadius = 1),
    GUIDE("npc.lumbridge_guide", Tile(3222, 3216), Direction.NORTH),
    MELEE_TUTOR("npc.melee_combat_tutor", Tile(3217, 3222), Direction.EAST),
    RANGED_TUTOR("npc.ranged_combat_tutor", Tile(3217, 3223), Direction.EAST),
    MAGIC_TUTOR("npc.magic_combat_tutor", Tile(3217, 3224), Direction.EAST),
}
