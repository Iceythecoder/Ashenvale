package org.alter.plugins.content.combat.strategy

import org.alter.api.EquipmentType
import org.alter.api.ProjectileType
import org.alter.api.Skills
import org.alter.api.WeaponType
import org.alter.api.cfg.Animation
import org.alter.api.ext.getVarbit
import org.alter.api.ext.hasEquipped
import org.alter.api.ext.hasWeaponType
import org.alter.api.ext.heal
import org.alter.api.ext.playSound
import org.alter.game.model.Graphic
import org.alter.game.model.Tile
import org.alter.game.model.combat.XpMode
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.entity.Projectile
import org.alter.game.model.social.FriendsChat
import org.alter.plugins.content.combat.ArcaneSigil
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.CombatConfigs
import org.alter.plugins.content.combat.WarriorImpact
import org.alter.plugins.content.combat.createProjectile
import org.alter.plugins.content.combat.dealHit
import org.alter.plugins.content.combat.formula.MagicCombatFormula
import org.alter.plugins.content.combat.strategy.magic.CombatSpell
import org.alter.plugins.content.magic.MagicSpells

/**
 * @author Tom <rspsmods@gmail.com>
 */
object MagicCombatStrategy : CombatStrategy {
    private const val SIGIL_BOLTS = 3
    private const val CLIENT_CYCLES_PER_TICK = 30
    private const val BOLT_SPACING = 7

    override fun getAttackRange(pawn: Pawn): Int = 10

    override fun canAttack(
        pawn: Pawn,
        target: Pawn,
    ): Boolean {
        if (pawn is Player) {
            val spell = pawn.attr[Combat.CASTING_SPELL]!!
            val requirements = MagicSpells.getMetadata(spell.id)
            if (requirements != null && !MagicSpells.canCast(pawn, requirements)) {
                return false
            }
        }
        return true
    }

    override fun attack(
        pawn: Pawn,
        target: Pawn,
    ) {
        val spell = pawn.attr[Combat.CASTING_SPELL]!!
        val sigil = (pawn as? Player)?.let(ArcaneSigil::consume)
        if (pawn is Player) {
            MagicSpells.getMetadata(spell.id)?.let { requirement -> MagicSpells.removeRunes(pawn, requirement) }
        }
        val staffSpecial = sigil != null && pawn is Player &&
            pawn.hasWeaponType(WeaponType.MAGIC_STAFF, WeaponType.STAFF, WeaponType.TRIDENT, WeaponType.STAFF_HALBERD)
        pawn.animate(if (staffSpecial) Animation.TUMEKENS_SHADOW_ATTACK else spell.castAnimation)
        spell.castGfx?.let { pawn.graphic(it) }
        if (sigil != null && pawn is Player) pawn.avatar.extendedInfo.setSpotAnim(1, sigil.effect, 0, 0)
        if (pawn is Player && spell.castSound != -1) pawn.playSound(id = spell.castSound, volume = 1, delay = 0)

        val accuracy = MagicCombatFormula.getAccuracy(pawn, target)
        val maxHit = MagicCombatFormula.getMaxHit(pawn, target)
        if (sigil == null) {
            val projectile = pawn.createProjectile(
                target, gfx = spell.projectile, type = ProjectileType.MAGIC, endHeight = spell.projectilEndHeight,
            )
            spell.impactGfx?.let { target.graphic(Graphic(it.id, it.height, projectile.lifespan)) }
            if (spell.projectile > 0) pawn.world.spawn(projectile)
            applyBolt(pawn, target, spell, null, accuracy, maxHit)
        } else {
            castSigilVolley(pawn, target, spell, sigil, accuracy, maxHit)
        }
    }

    private fun castSigilVolley(
        pawn: Pawn,
        target: Pawn,
        spell: CombatSpell,
        sigil: ArcaneSigil,
        accuracy: Double,
        maxHit: Int,
    ) {
        val world = pawn.world
        val magic = ProjectileType.MAGIC
        val travel = Combat.getProjectileLifespan(pawn, target.tile, magic)
        val latestLaunch = magic.delay + (SIGIL_BOLTS - 1) * BOLT_SPACING
        val arrival = ((latestLaunch + travel + CLIENT_CYCLES_PER_TICK - 1) / CLIENT_CYCLES_PER_TICK) * CLIENT_CYCLES_PER_TICK
        if (spell.projectile > 0) {
            repeat(SIGIL_BOLTS) { index ->
                val spread = (index - 1) * 9
                val launch = magic.delay + index * BOLT_SPACING
                val endHeight = spell.projectilEndHeight.takeIf { it >= 0 } ?: magic.endHeight
                world.spawn(
                    Projectile.Builder()
                        .setTiles(start = pawn.tile, target = target)
                        .setGfx(spell.projectile)
                        .setHeights(magic.startHeight + spread, (endHeight + spread).coerceAtLeast(0))
                        .setSlope(magic.angle, magic.steepness)
                        .setTimes(delay = launch, lifespan = arrival - launch)
                        .build(),
                )
            }
        }

        val startCycle = world.currentCycle
        val impactTicks = arrival / CLIENT_CYCLES_PER_TICK
        val targetIndex = target.index
        world.queue {
            wait { Math.floorMod(world.currentCycle - startCycle, Int.MAX_VALUE) >= impactTicks }
            if (target.index != targetIndex || pawn.tile.height != target.tile.height || !Combat.canEngage(pawn, target)) return@queue
            if (target !is Npc) spell.impactGfx?.let { target.graphic(Graphic(it.id, it.height, 0)) }
            repeat(SIGIL_BOLTS) { index ->
                applyBolt(pawn, target, spell, sigil, accuracy, maxHit, firstBolt = index == 0, finalBolt = index == SIGIL_BOLTS - 1)
            }
        }
    }

    private fun applyBolt(
        pawn: Pawn,
        target: Pawn,
        spell: CombatSpell,
        sigil: ArcaneSigil?,
        accuracy: Double,
        maxHit: Int,
        firstBolt: Boolean = false,
        finalBolt: Boolean = false,
    ) {
        val world = pawn.world
        val landHit = accuracy >= world.randomDouble()

        val hitDelay = if (sigil == null) getHitDelay(pawn.getCentreTile(), target.getCentreTile()) else 0
        val priest = (pawn as? Player)?.takeIf { it.isPriest }
        val hasArcaneRing = pawn is Player && pawn.hasEquipped(EquipmentType.RING, "item.ring_of_the_lost_arcane")
        var healing = 0
        val damage = pawn.dealHit(
            target = target,
            maxHit = maxHit,
            landHit = landHit,
            delay = hitDelay,
            transformDamage = { rolled ->
                val damage = if (hasArcaneRing && rolled > 0) rolled + 1 else rolled
                if (sigil == ArcaneSigil.MAGE) return@dealHit damage + (damage + 3) / 4
                if (priest == null) return@dealHit damage
                val diverted = damage / if (sigil == ArcaneSigil.PRIEST) 2 else 4
                if (damage > 0) healing = diverted.coerceAtLeast(1)
                damage - diverted
            },
        ) { hit ->
            if (firstBolt && sigil != null) WarriorImpact.showCaster(target, sigil)
            if (priest != null && priest.isOnline && !priest.isDead() && healing > 0 &&
                hit.hit.hitmarks.any { it.damage > 0 }
            ) {
                healPriestParty(priest, healing)
            }
        }.hit.hitmarks.sumOf { it.damage }

        if (finalBolt && sigil == ArcaneSigil.MAGE) {
            val extra = (target.getMaxHp() + 19) / 20
            pawn.dealHit(target, extra, landHit = true, delay = hitDelay, minHit = extra, transformDamage = { extra })
        }

        if (damage >= 0 && pawn.entityType.isPlayer) {
            addCombatXp(pawn as Player, target, damage, spell)
        }
    }

    private fun healPriestParty(priest: Player, amount: Int) {
        val recipients = FriendsChat.members(priest).toMutableSet()
        recipients.add(priest)
        for (player in recipients) {
            if (!player.isDead() && player.getCurrentHp() < player.getMaxHp()) player.heal(amount)
        }
    }

    fun getHitDelay(
        start: Tile,
        target: Tile,
    ): Int {
        val distance = start.getDistance(target)
        return 2 + Math.floor((1.0 + distance) / 3.0).toInt()
    }

    private fun addCombatXp(
        player: Player,
        target: Pawn,
        damage: Int,
        spell: CombatSpell,
    ) {
        val modDamage = if (target.entityType.isNpc) Math.min(target.getCurrentHp(), damage) else damage
        val mode = CombatConfigs.getXpMode(player)
        val multiplier = if (target is Npc) Combat.getNpcXpMultiplier(target) else 1.0
        val baseXp = spell.baseXp

        if (mode == XpMode.MAGIC) {
            val defensive =
                !player.attr.has(Combat.MANUAL_CAST) && player.getVarbit(
                    Combat.SELECTED_AUTOCAST_VARBIT,
                ) != 0 && player.getVarbit(Combat.DEFENSIVE_MAGIC_CAST_VARBIT) != 0
            if (!defensive) {
                player.addXp(Skills.MAGIC, (modDamage * 2.0 * multiplier) + baseXp)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            } else {
                player.addXp(Skills.MAGIC, (modDamage * 1.33 * multiplier) + baseXp)
                player.addXp(Skills.DEFENCE, modDamage * multiplier)
                player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
            }
        } else if (mode == XpMode.SHARED) {
            player.addXp(Skills.MAGIC, (modDamage * 1.33 * multiplier) + baseXp)
            player.addXp(Skills.DEFENCE, modDamage * multiplier)
            player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
        } else {
            player.addXp(Skills.MAGIC, (modDamage * 2.0 * multiplier) + baseXp)
            player.addXp(Skills.HITPOINTS, modDamage * 1.33 * multiplier)
        }
    }
}
