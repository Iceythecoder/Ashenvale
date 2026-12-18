package org.alter.plugins.content.combat.strategy

import org.alter.api.EquipmentType

import org.alter.api.Skills
import org.alter.api.WeaponType
import org.alter.api.ext.hasEquipped
import org.alter.api.ext.hasWeaponType
import org.alter.api.ext.playSound
import org.alter.game.model.combat.XpMode
import org.alter.game.model.entity.AreaSound
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.CombatConfigs
import org.alter.plugins.content.combat.WarriorLifesteal
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MeleeCombatFormula
import java.lang.IllegalStateException

/**
 * @author Tom <rspsmods@gmail.com>
 */
object MeleeCombatStrategy : CombatStrategy {
    private val vampyreBossNames = setOf(
        "count draynor",
        "damien leucurte",
        "dessous",
        "kroy",
        "ranis drakan",
        "vanstrom klause",
        "verzik vitur",
    )
    private val namedGoblins = setOf(
        "general bentnoze",
        "general wartface",
        "grubfoot",
        "oldak",
        "sergeant grimspike",
        "sergeant mossfists",
        "sergeant slimetoes",
        "sergeant steelwill",
        "sergeant strongstack",
        "wormbrain",
        "zanik",
    )

    override fun getAttackRange(pawn: Pawn): Int {
        if (pawn is Player) {
            val halberd = pawn.hasWeaponType(WeaponType.HALBERD)
            return if (halberd) 2 else 1
        }
        return 1
    }

    override fun canAttack(
        pawn: Pawn,
        target: Pawn,
    ): Boolean {
        return true
    }

    override fun attack(
        pawn: Pawn,
        target: Pawn,
    ) {
        val world = pawn.world
        val animation = CombatConfigs.getAttackAnimation(pawn)
        pawn.animate(animation)
        if (target is Player) {
            when (pawn) {
                is Npc -> {
                    CombatConfigs.getCombatDef(pawn)!!.let {
                        if (it.defaultAttackSoundArea) {
                            world.spawn(
                                AreaSound(pawn.tile, it.defaultAttackSound, it.defaultAttackSoundRadius, it.defaultAttackSoundVolume),
                            )
                        } else {
                            target.playSound(pawn.combatDef.defaultAttackSound, pawn.combatDef.defaultAttackSoundVolume)
                        }
                    }
                }
                is Player -> {
                    // @TODO Later
                }
            }
        }
        val formula = MeleeCombatFormula
        val accuracy = formula.getAccuracy(pawn, target)
        val maxHit = formula.getMaxHit(pawn, target)
        val landHit = accuracy >= world.randomDouble()

        val damage = pawn.dealHit(
            target = target,
            maxHit = maxHit,
            landHit = landHit,
            delay = 1,
            damageBonusPercent = weaponDamageBonus(pawn, target),
            onHit = { applied ->
                if (pawn is Player) WarriorLifesteal.apply(pawn, target, applied.hit.hitmarks.sumOf { it.damage })
            },
        ).hit.hitmarks.sumOf { it.damage }

        if (damage > 0 && pawn.entityType.isPlayer) {
            addCombatXp(pawn as Player, target, damage)
        }
    }

    internal fun goblinDamageBonus(pawn: Pawn, target: Pawn): Int {
        if (pawn !is Player || target !is Npc || !pawn.hasEquipped(EquipmentType.WEAPON, "item.goblin_destroyer")) return 0
        val name = target.def.name?.lowercase() ?: return 0
        return if ("goblin" in name || name in namedGoblins) 5 else 0
    }

    internal fun weaponDamageBonus(pawn: Pawn, target: Pawn): Int {
        if (pawn is Player && target is Npc && pawn.hasEquipped(EquipmentType.WEAPON, "item.forgotten_vampire_slasher_t1")) {
            return if (isVampyreBoss(target) || "vampyre" in target.species) 5 else 0
        }
        return goblinDamageBonus(pawn, target)
    }

    internal fun isVampyreBoss(target: Npc): Boolean =
        target.def.name?.lowercase() in vampyreBossNames || "vampyre_boss" in target.species

    private fun addCombatXp(
        player: Player,
        target: Pawn,
        damage: Int,
    ) {
        val modDamage = if (target.entityType.isNpc) Math.min(target.getCurrentHp(), damage) else damage
        val mode = CombatConfigs.getXpMode(player)
        val multiplier = if (target is Npc) Combat.getNpcXpMultiplier(target) else 1.0

        when (mode) {
            XpMode.ATTACK -> {
                player.addXp(Skills.ATTACK, modDamage * 4.0 * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
            XpMode.STRENGTH -> {
                player.addXp(Skills.STRENGTH, modDamage * 4.0 * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
            XpMode.DEFENCE -> {
                player.addXp(Skills.DEFENCE, modDamage * 4.0 * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
            XpMode.SHARED -> {
                player.addXp(Skills.ATTACK, modDamage * 1.33 * multiplier)
                player.addXp(Skills.STRENGTH, modDamage * 1.33 * multiplier)
                player.addXp(Skills.DEFENCE, modDamage * 1.33 * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
            else -> throw IllegalStateException("Unknown $mode in MeleeCombatStrategy.")
        }
    }
}
