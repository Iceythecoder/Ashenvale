package org.alter.plugins.content.areas.lumbridge.spawns

import org.alter.api.cfg.Animation
import org.alter.api.ext.npc
import org.alter.game.Server
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.combat.NpcCombatDef
import org.alter.game.model.entity.Npc
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository

class WizardsTowerVampyresPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        spawnGroup(JUVENILE, juvenileTiles)
        spawnGroup(FERAL, feralTiles)
    }

    companion object {
        const val JUVENILE = "npc.vampyre_juvenile_4436"
        const val FERAL = "npc.feral_vampyre_3237"
        private const val COW_RESPAWN_TICKS = 45

        private val juvenileCombat = NpcCombatDef.DEFAULT.copy(
            attack = 22,
            strength = 24,
            defence = 1,
            magic = 1,
            ranged = 1,
            hitpoints = 40,
            attackAnimation = Animation.VAMPIRE_ATTACK,
            respawnDelay = COW_RESPAWN_TICKS,
            bonuses = defenceBonuses(-15),
            species = setOf("vampyre"),
        )
        private val feralCombat = juvenileCombat.copy(
            attack = 24,
            strength = 26,
            hitpoints = 55,
            // 20% more effective armour: round (64 - 15) * 1.20 to 59.
            bonuses = defenceBonuses(-5),
        )

        fun configureCombat(npc: Npc, feral: Boolean) {
            val combat = if (feral) feralCombat else juvenileCombat
            npc.combatDef = combat
            combat.bonuses.forEachIndexed { index, bonus -> npc.equipmentBonuses[index] = bonus }
            npc.setCurrentHp(combat.hitpoints)
            npc.attackRatePercent = if (feral) 125 else 115
        }

        fun isTowerSpawn(npc: Npc): Boolean =
            npc.spawnTile in juvenileTiles || npc.spawnTile in feralTiles

        private fun defenceBonuses(bonus: Int): List<Int> = List(5) { 0 } + List(5) { bonus }

        private fun isOnIsland(tile: Tile): Boolean =
            tile.height == 0 && tile.x in 3088..3126 && tile.z in 3143..3176 &&
                (tile.z <= 3171 || tile.x <= 3107)

        private val juvenileTiles = setOf(
            Tile(3100, 3172), Tile(3098, 3169), Tile(3096, 3167), Tile(3098, 3163),
            Tile(3096, 3162), Tile(3099, 3158), Tile(3101, 3154), Tile(3102, 3151),
            Tile(3106, 3147), Tile(3112, 3150),
        )

        private val feralTiles = setOf(
            Tile(3116, 3151), Tile(3119, 3153), Tile(3122, 3156), Tile(3123, 3159),
            Tile(3121, 3162), Tile(3120, 3166), Tile(3117, 3169),
        )
    }

    private fun spawnGroup(name: String, tiles: Set<Tile>) {
        onNpcSpawn(name) {
            if (npc.spawnTile in tiles) {
                configureCombat(npc, name == FERAL)
                npc.respawns = true
                npc.movementArea = ::isOnIsland
            }
        }
        for (tile in tiles) spawnNpc(name, tile, walkRadius = 20)
    }
}
