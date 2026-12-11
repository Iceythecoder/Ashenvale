package org.alter.plugins.content.npcs

import org.alter.api.*
import org.alter.api.cfg.*
import org.alter.api.dsl.*
import org.alter.api.ext.*
import org.alter.game.*
import org.alter.game.model.*
import org.alter.game.model.attr.*
import org.alter.game.model.container.*
import org.alter.game.model.container.key.*
import org.alter.game.model.entity.*
import org.alter.game.model.item.*
import org.alter.game.model.queue.*
import org.alter.game.model.shop.*
import org.alter.game.model.timer.*
import org.alter.game.plugin.*
import org.alter.plugins.content.combat.isBeingAttacked
import org.alter.rscm.RSCM.getRSCM

/**
 *  @author <a href="https://github.com/CloudS3c">Cl0ud</a>
 *  @author <a href="https://www.rune-server.ee/members/376238-cloudsec/">Cl0ud</a>
 *
 */
class CowPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {
        
    init {
        val cow_npc_list =
            listOf(
                "npc.cow",
            )

        val COW_YELL_DELAY = TimerKey()
        val rawBeef = getRSCM("item.raw_beef")
        listOf(
            "npc.cow", "npc.cow_2791", "npc.cow_2793", "npc.cow_2795",
            "npc.cow_calf", "npc.cow_calf_2794", "npc.cow_calf_2801",
            "npc.cow_5842", "npc.cow_6401", "npc.cow_10598",
        ).forEach { cow ->
            onNpcDeath(cow) {
                val owner = npc.attr[KILLER_ATTR]?.get() as? Player
                world.spawn(GroundItem(rawBeef, 1, npc.tile, owner))
            }
        }

        cow_npc_list.forEach { cow ->
            onNpcSpawn(npc = cow) {
                val npc = npc
                npc.timers[COW_YELL_DELAY] = world.random(100..200)
            }
        }

        onTimer(COW_YELL_DELAY) {
            val npc = npc
            if (!npc.isBeingAttacked()) {
                npc.forceChat("Moo")
            }
            npc.timers[COW_YELL_DELAY] = world.random(100..200)
        }

        cow_npc_list.forEach {
            setCombatDef(it) {
                configs {
                    attackSpeed = 6
                    respawnDelay = 45
                    poisonChance = 0.0
                    venomChance = 0.0
                }
                stats {
                    hitpoints = 8
                    attack = 1
                    strength = 1
                    defence = 1
                    magic = 1
                    ranged = 1
                }

                bonuses {
                    defenceStab = -21
                    defenceSlash = -21
                    defenceCrush = -21
                    defenceMagic = -21
                    defenceRanged = -21
                }

                anims {
                    attack = Animation.COW_ATTACK
                    block = Animation.COW_HIT
                    death = Animation.COW_DEATH
                }

                sound {
                    attackSound = Sound.COW_ATTACK
                    blockSound = Sound.COW_HIT
                    deathSound = Sound.COW_DEATH
                }

                drops {
                    always {
                        add(getRSCM("item.bones"))
                        add(getRSCM("item.cowhide"))
                    }
                }
            }
        }
    }
}
