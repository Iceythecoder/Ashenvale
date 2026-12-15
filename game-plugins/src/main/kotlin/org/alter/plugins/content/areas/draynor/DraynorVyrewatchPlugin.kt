package org.alter.plugins.content.areas.draynor

import dev.openrune.cache.CacheManager.getNpc
import dev.openrune.cache.tools.DraynorVyrewatchPacking
import org.alter.game.Server
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

class DraynorVyrewatchPlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    init {
        val scouts = listOf(Tile(3116, 3254), Tile(3114, 3245), Tile(3116, 3236), Tile(3107, 3220))
        val rampagers = listOf(Tile(3115, 3271), Tile(3126, 3278), Tile(3127, 3286), Tile(3115, 3282))
        register("npc.vyrewatch_scout", DraynorVyrewatchPacking.SCOUT, scouts, 4701, 4704, 4708)
        register("npc.vyrewatch_rampager", DraynorVyrewatchPacking.RAMPAGER, rampagers, 4685, 4691, 4697)
        register("npc.vampyre_tank", DraynorVyrewatchPacking.TANK, tankSpawns, 4701, 4704, 4708)
    }

    companion object {
        internal val tankSpawns = listOf(Tile(3097, 3326), Tile(3082, 3326), Tile(3127, 3326))
    }

    private fun register(name: String, id: Int, tiles: List<Tile>, attack: Int, block: Int, death: Int) {
        val npc = getNpc(id)
        setCombatDef(name, NpcCombatDef.DEFAULT.copy(
            attack = npc.attack,
            strength = npc.strength,
            defence = npc.defence,
            hitpoints = npc.hitpoints,
            ranged = npc.ranged,
            magic = npc.magic,
            attackAnimation = attack,
            blockAnimation = block,
            deathAnimation = listOf(death),
            species = setOf("vampyre"),
        ))
        tiles.forEach { spawnNpc(name, it) }
    }
}
