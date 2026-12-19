package org.alter.plugins.content.combat

import dev.openrune.cache.tools.FeralFighterEffects
import org.alter.api.HitType
import org.alter.api.cfg.Animation
import org.alter.api.cfg.Graphic
import org.alter.api.ext.hit
import org.alter.api.ext.inWilderness
import org.alter.api.ext.message
import org.alter.game.model.Direction
import org.alter.game.model.Tile
import org.alter.game.model.TileGraphic
import org.alter.game.model.attr.STARTER_CLASS_ATTR
import org.alter.game.model.collision.rayCast
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.timer.SPELL_MOVEMENT_SLOW
import org.alter.game.model.timer.TimerKey
import org.alter.rscm.RSCM.getRSCM
import kotlin.math.abs

internal enum class MageAreaAbilities(val item: String, val cooldownTicks: Int, val targeted: Boolean) {
    BLIZZARD("item.ice_blizzard", 30, true),
    BREATH("item.dragons_breath", 15, false),
    IMPLOSION("item.arcane_implosion", 40, true);

    val cooldown = TimerKey("mage_area_${name.lowercase()}_cooldown")

    fun activate(player: Player) {
        if (!canCast(player)) return
        if (targeted) {
            GroundSpellTarget.select(player, ordinal + 1, 8, { canCast(player) }) { begin(player, it) }
        } else {
            GroundSpellTarget.cancel(player)
            begin(player, player.tile)
        }
    }

    private fun canCast(player: Player): Boolean {
        if (player.attr[STARTER_CLASS_ATTR] != "Mage" || !player.isAlive() || !player.lock.canAttack() ||
            !player.inventory.contains(getRSCM(item))
        ) return false
        if (!player.timers.has(cooldown)) return true
        player.message("That ability is still recharging.")
        return false
    }

    private fun begin(player: Player, centre: Tile) {
        SigilCooldowns.start(player, cooldown, cooldownTicks * player.world.gameContext.cycleTime)
        player.animate(Animation.TUMEKENS_SHADOW_ATTACK)
        player.graphic(FeralFighterEffects.MAGE)
        if (targeted) player.faceTile(centre)
        when (this) {
            BLIZZARD -> blizzard(player, centre)
            BREATH -> breath(player)
            IMPLOSION -> implosion(player, centre)
        }
    }

    private fun blizzard(player: Player, centre: Tile) {
        val world = player.world
        world.queue {
            for (tick in 1..10) {
                wait(1)
                if (!casterNear(player, centre)) return@queue
                if (tick % 2 == 1) world.spawn(TileGraphic(centre, Graphic.ICE_BARRAGE_HIT, 0))
                for (target in foes(player, centre, 2)) {
                    target.timers[SPELL_MOVEMENT_SLOW] = 2
                    if (tick % 2 == 1) target.graphic(Graphic.ICE_BARRAGE_HIT)
                    damage(player, target, 9)
                }
            }
        }
    }

    private fun breath(player: Player) {
        val origin = player.tile
        val facing = player.getCombatTarget()?.takeIf { it.isAlive() && it.tile.height == origin.height }
            ?.let { Direction.between(origin, it.tile) }
            ?.takeUnless { it == Direction.NONE } ?: player.faceDirection
        player.world.spawn(TileGraphic(origin, Graphic.FIRE_SURGE_CAST, 0))
        for (x in -4..4) for (z in -4..4) {
            val tile = origin.transform(x, z)
            if (inCone(x, z, facing) && player.world.lineValidator.rayCast(origin, tile, projectile = true)) {
                player.world.spawn(TileGraphic(tile, Graphic.FIRE_WAVE_HIT, 0))
            }
        }
        for (target in foes(player, origin, 4)) {
            if (!tiles(target).any { inCone(it.x - origin.x, it.z - origin.z, facing) }) continue
            val crit = player.world.random(1) == 1
            target.graphic(Graphic.FIRE_SURGE_HIT)
            damage(player, target, if (crit) 54 else 45, crit)
        }
    }

    private fun implosion(player: Player, centre: Tile) {
        val world = player.world
        val tagged = mutableSetOf<Pawn>()
        world.spawn(TileGraphic(centre, Graphic.SHADOW_BARRAGE_HIT, 0))
        world.queue {
            for (tick in 1..4) {
                wait(1)
                if (!casterNear(player, centre)) return@queue
                world.spawn(TileGraphic(centre, Graphic.SHADOW_BARRAGE_HIT, 0))
                for (target in foes(player, centre, 2)) {
                    if (tagged.add(target)) applyImplosionDot(player, target, centre)
                    if (tick % 2 == 0) pull(target, centre)
                }
            }
            for (target in foes(player, centre, 2)) {
                target.graphic(Graphic.TUMEKENS_SHADOW_HIT)
                damage(player, target, world.random(25..42))
            }
        }
    }

    private fun applyImplosionDot(player: Player, target: Pawn, centre: Tile) {
        val world = player.world
        val total = world.random(12..29)
        damage(player, target, total / 4 + if (total % 4 > 0) 1 else 0)
        world.queue {
            for (pulse in 1..3) {
                wait(1)
                if (!casterNear(player, centre) || !canHit(player, target, centre)) return@queue
                damage(player, target, total / 4 + if (pulse < total % 4) 1 else 0)
            }
        }
    }

    companion object {
        fun inCone(x: Int, z: Int, facing: Direction): Boolean {
            val dx = facing.getDeltaX()
            val dz = facing.getDeltaZ()
            val forward = x * dx + z * dz
            val lateral = x * dz - z * dx
            return maxOf(abs(x), abs(z)) <= 4 && forward > 0 && abs(lateral) <= forward
        }

        private fun casterNear(player: Player, centre: Tile): Boolean =
            player.isOnline && player.isAlive() && player.attr[STARTER_CLASS_ATTR] == "Mage" &&
                player.tile.isWithinRadius(centre, 16) && sameInstance(player, centre)

        internal fun sameInstance(player: Player, tile: Tile): Boolean =
            player.world.instanceAllocator.getMap(player.tile) === player.world.instanceAllocator.getMap(tile)

        private fun tiles(pawn: Pawn): Sequence<Tile> = sequence {
            for (x in 0 until pawn.getSize()) for (z in 0 until pawn.getSize()) yield(pawn.tile.transform(x, z))
        }

        internal fun foes(player: Player, centre: Tile, radius: Int, eligible: (Pawn) -> Boolean = { true }): List<Pawn> {
            val targets = mutableListOf<Pawn>()
            fun add(target: Pawn) {
                if (!target.tile.isWithinRadius(centre, radius + target.getSize() - 1) ||
                    !eligible(target) || !canHit(player, target, centre)) return
                if (tiles(target).any { it.isWithinRadius(centre, radius) &&
                        (it == centre || player.world.lineValidator.rayCast(centre, it, projectile = true)) }) {
                    targets += target
                }
            }
            player.world.npcs.forEach(::add)
            if (player.inWilderness()) player.world.players.forEach { if (it.inWilderness()) add(it) }
            return targets
        }

        private fun canHit(player: Player, target: Pawn, centre: Tile): Boolean =
            player !== target && target.isAlive() && target.lock.canBeAttacked() &&
                target.tile.height == centre.height && sameInstance(player, target.tile) &&
                when (target) {
                    is Npc -> target.isSpawned() && target.isAttackable && target.combatDef.hitpoints > 0 &&
                        target.combatDef.slayerReq <= player.getSkills().getBaseLevel(org.alter.api.Skills.SLAYER) &&
                        (target.owner == null || target.owner === player)
                    is Player -> player.inWilderness() && target.inWilderness() && Combat.canEngage(player, target)
                    else -> false
                }

        internal fun damage(player: Player, target: Pawn, amount: Int, crit: Boolean = false) {
            val hit = target.hit(amount, if (crit) HitType.HIT_MAX else HitType.HIT, attackersIndex = player.index)
            hit.setCancelIf { !player.isOnline || !canHit(player, target, target.tile) }
            hit.addAction {
                val applied = hit.hitmarks.sumOf { it.damage }
                if (applied > 0) {
                    target.damageMap.add(player, applied)
                    Combat.postDamage(player, target)
                }
            }
        }

        private fun pull(target: Pawn, centre: Tile) {
            val start = target.tile
            val direction = Direction.between(start, centre)
            if (direction == Direction.NONE || !target.lock.canMove() ||
                !target.world.canTraverse(start, direction, target, target.getSize())) return
            val destination = start.step(direction)
            if (target.world.instanceAllocator.getMap(start) !== target.world.instanceAllocator.getMap(destination)) return
            if (target.world.players.any { it !== target && it.tile == destination }) return
            if (target.world.npcs.any { it !== target && it.isAlive() && tiles(it).any { tile -> tile == destination } }) return
            target.moveTo(destination)
        }
    }
}
