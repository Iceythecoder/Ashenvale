package org.alter.plugins.content.areas.draynor.spawns

import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

class DraynorSpawnsPlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    init {
        spawnNpc("npc.wise_old_man", x = 3093, z = 3252, direction = Direction.SOUTH)
    }
}
