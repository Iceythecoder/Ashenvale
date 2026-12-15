package org.alter.plugins.content.areas.lumbridge.npcs

import org.alter.api.ext.npc
import org.alter.game.Server
import org.alter.game.info.NpcInfo
import org.alter.game.model.Direction
import org.alter.game.model.LockState
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

class TrainingDummyPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        val dummy = "npc.combat_dummy_2668"
        val tile = Tile(3217, 3226, 0)
        spawnNpc(dummy, tile, direction = Direction.EAST)

        onNpcSpawn(dummy) {
            if (npc.spawnTile == tile) {
                npc.combatDef = NpcCombatDef.DEFAULT.copy(
                    hitpoints = 100,
                    blockAnimation = -1,
                    deathAnimation = emptyList(),
                    respawnDelay = 1,
                )
                npc.setCurrentHp(npc.combatDef.hitpoints)
                npc.attackableOverride = true
                npc.lock = LockState.FULL
                NpcInfo(npc).setOnlyAttackOpVisible()
            }
        }
    }
}
