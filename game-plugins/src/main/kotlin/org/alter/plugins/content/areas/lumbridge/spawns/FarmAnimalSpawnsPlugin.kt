package org.alter.plugins.content.areas.lumbridge.spawns

import org.alter.api.cfg.Animation
import org.alter.api.cfg.Sound
import org.alter.api.dsl.setCombatDef
import org.alter.game.Server
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.rscm.RSCM.getRSCM

class FarmAnimalSpawnsPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        val chicken = CHICKEN
        setCombatDef(chicken) {
            configs {
                attackSpeed = 4
                respawnDelay = 25
            }
            stats {
                hitpoints = 3
                attack = 1
                strength = 1
                defence = 1
                ranged = 1
                magic = 1
            }
            bonuses {
                strengthBonus = -64
                defenceStab = -42
                defenceSlash = -42
                defenceCrush = -42
                defenceRanged = -42
                defenceMagic = -42
            }
            anims {
                attack = Animation.CHICKEN_ATTACK
                block = Animation.CHICKEN_DEFEND
                death = Animation.CHICKEN_DEATH
            }
            sound {
                attackSound = Sound.CHICKEN_ATTACK
                blockSound = Sound.CHICKEN_HIT
                deathSound = Sound.CHICKEN_DEATH
            }
            drops {
                always {
                    add(getRSCM("item.bones"))
                    add(getRSCM("item.raw_chicken"))
                }
                main(weight = 127) {
                    add(getRSCM("item.feather"), amount = 5, weight = 63)
                    add(getRSCM("item.feather"), amount = 15, weight = 32)
                    add(null, amount = 1, weight = 32, block = { false })
                }
            }
        }

        chickenTiles.filter { it.z <= 3294 }.shuffled().take(7).forEach {
            spawnNpc(chicken, it, walkRadius = 1)
        }
        chickenTiles.filter { it.z > 3294 }.shuffled().take(6).forEach {
            spawnNpc(chicken, it, walkRadius = 1)
        }

        for (band in listOf(3280..3285, 3286..3290, 3291..3296)) {
            cowTiles.filter { it.z in band }.shuffled().take(10).forEach {
                spawnNpc("npc.cow", it, walkRadius = 2)
            }
        }
    }

    companion object {
        const val CHICKEN = "npc.chicken_2804"

        fun isChickenFarmSpawn(tile: Tile): Boolean = tile in chickenTiles

        // Ground-floor tiles inside the fences, with no terrain block or location footprint.
        private val chickenTiles = listOf(
            row(3291, 3232..3235), row(3292, 3232..3235), row(3293, 3232..3235),
            row(3294, 3232..3235), row(3295, 3233..3235), row(3296, 3234..3235),
            row(3297, 3234..3235), row(3298, 3234..3234), row(3299, 3234..3235),
        ).flatten()

        private val cowTiles = listOf(
            row(3280, 3251..3251, 3255..3258, 3262..3262),
            row(3281, 3252..3253, 3255..3259, 3262..3262),
            row(3282, 3256..3256, 3260..3262),
            row(3283, 3256..3256, 3261..3262),
            row(3284, 3253..3256, 3258..3259, 3262..3262),
            row(3285, 3252..3253, 3255..3255, 3258..3259),
            row(3286, 3251..3252, 3257..3260),
            row(3287, 3249..3251, 3258..3260),
            row(3288, 3249..3253, 3258..3261),
            row(3289, 3249..3249, 3251..3252, 3258..3260, 3262..3262),
            row(3290, 3249..3262), row(3291, 3249..3262),
            row(3292, 3249..3250, 3252..3262),
            row(3293, 3249..3262), row(3294, 3250..3262),
            row(3295, 3251..3262), row(3296, 3249..3262),
        ).flatten()

        private fun row(y: Int, vararg spans: IntRange): List<Tile> =
            spans.flatMap { span -> span.map { x -> Tile(x, y, 0) } }
    }
}
