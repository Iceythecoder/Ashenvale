package org.alter.plugins.content.combat

import org.alter.api.cfg.Animation
import org.alter.api.ext.message
import org.alter.game.model.LockState
import org.alter.game.model.Tile
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.collision.get
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.stopMovement
import org.alter.game.model.timer.FROZEN_TIMER
import org.alter.game.model.timer.OFFENSIVE_CHARGE_ROOT
import org.rsmod.routefinder.flag.CollisionFlag
import kotlin.math.atan2
import kotlin.math.roundToInt

internal object OffensiveCharge {
    private const val RANGE = 10
    private const val ROOT_MILLIS = 2_000
    private const val COOLDOWN_MILLIS = 15_000
    private const val LANDING_BLOCKERS = CollisionFlag.LOC or CollisionFlag.LOC_ROUTE_BLOCKER or
        CollisionFlag.GROUND_DECOR or CollisionFlag.BLOCK_WALK or CollisionFlag.BLOCK_PLAYERS
    private val armed = AttributeKey<Boolean>(resetOnDeath = true)

    fun activate(player: Player) {
        if (player.isDead() || !player.lock.canItemInteract()) return
        if (!player.isWarrior) {
            player.message("Only Warriors can use Offensive Charge.")
            return
        }
        val remaining = SigilCooldowns.secondsLeft(player, SigilCooldowns.offensiveCharge)
        if (remaining > 0) {
            player.message("Offensive Charge is ready in ${remaining}s.")
            return
        }
        player.attr[armed] = true
        val target = player.getCombatTarget()
        if (target == null || !tryCharge(player, target)) {
            player.message("Offensive Charge is ready. Attack a target within 10 tiles to charge.")
        }
    }

    fun reset(player: Player) {
        player.attr.remove(armed)
        SigilCooldowns.reset(player, SigilCooldowns.offensiveCharge)
    }

    fun tryCharge(player: Player, target: Pawn): Boolean {
        if (player.attr[armed] != true || !player.isWarrior || player.lock != LockState.NONE ||
            player.timers.has(FROZEN_TIMER) || player.timers.has(OFFENSIVE_CHARGE_ROOT) ||
            player.timers.has(SigilCooldowns.offensiveCharge)
        ) return false
        val origin = player.tile
        val targetTile = target.tile
        if (target === player || origin.height != targetTile.height || target.lock != LockState.NONE ||
            origin.getChebyshevDistance(targetTile) > RANGE || !Combat.canEngage(player, target) ||
            !NormalNpcCombat.canTarget(player, target)
        ) return false
        val instances = player.world.instanceAllocator
        if (instances.getMap(origin) !== instances.getMap(targetTile)) return false
        val destination = aimTile(origin, target)
        val targetIndex = target.index
        val start = player.world.currentCycle

        player.attr.remove(armed)
        SigilCooldowns.start(player, SigilCooldowns.offensiveCharge, COOLDOWN_MILLIS)
        player.stopMovement()
        target.stopMovement()
        player.facePawn(target)
        player.lock = LockState.FULL_WITH_DAMAGE_IMMUNITY
        target.lock = LockState.FULL
        player.timers[OFFENSIVE_CHARGE_ROOT] = 2
        target.timers[OFFENSIVE_CHARGE_ROOT] = maxOf(
            2, if (target.timers.has(OFFENSIVE_CHARGE_ROOT)) target.timers[OFFENSIVE_CHARGE_ROOT] else 0,
        )
        NormalNpcCombat.recordAttack(player, target)
        val angle = (atan2((origin.x - destination.x).toDouble(), (origin.z - destination.z).toDouble()) *
            (1024 / Math.PI)).roundToInt() and 2047
        player.avatar.extendedInfo.setExactMove(
            deltaX1 = 0, deltaZ1 = 0, delay1 = 0,
            deltaX2 = destination.x - origin.x, deltaZ2 = destination.z - origin.z, delay2 = 30,
            angle = angle,
        )

        player.world.queue {
            wait { player.world.currentCycle != start }
            if (player.lock == LockState.FULL_WITH_DAMAGE_IMMUNITY) player.lock = LockState.NONE
            player.timers.remove(OFFENSIVE_CHARGE_ROOT)
            if (target.lock == LockState.FULL) target.lock = LockState.NONE
            if (!player.isOnline || player.isDead() || player.tile != origin || target.index != targetIndex ||
                target.tile != targetTile || !Combat.canEngage(player, target)
            ) return@queue

            val landing = safeLanding(player, target, destination) ?: return@queue
            player.moveTo(landing)
            val tick = player.world.gameContext.cycleTime
            // The landing tick also decrements timers.
            val rootTicks = (ROOT_MILLIS + tick - 1) / tick + 1
            target.timers[OFFENSIVE_CHARGE_ROOT] = maxOf(
                rootTicks, if (target.timers.has(OFFENSIVE_CHARGE_ROOT)) target.timers[OFFENSIVE_CHARGE_ROOT] else 0,
            )
            react(target)
            val damage = 30 + ((target.getMaxHp().toLong() + 39) / 40).toInt()
            player.dealHit(target, damage, landHit = true, delay = 0, minHit = damage, transformDamage = { damage }) {
                if (!target.isDead() && player.tile == landing) player.attack(target)
            }
        }
        return true
    }

    private fun aimTile(origin: Tile, target: Pawn): Tile {
        val tile = target.tile
        val size = target.getSize()
        return (-1..size).flatMap { x ->
            (-1..size).mapNotNull { z ->
                if ((x in 0 until size) == (z in 0 until size)) null else tile.transform(x, z)
            }
        }.minBy { distanceSquared(origin, it) }
    }

    private fun safeLanding(player: Player, target: Pawn, destination: Tile): Tile? {
        val world = player.world
        val instance = world.instanceAllocator.getMap(player.tile)
        val size = target.getSize()
        fun isOpen(tile: Tile): Boolean =
            world.instanceAllocator.getMap(tile) === instance &&
                ((tile.x - target.tile.x) !in 0 until size || (tile.z - target.tile.z) !in 0 until size) &&
                world.collision[tile] and LANDING_BLOCKERS == 0

        if (isOpen(destination)) return destination
        // Include the original tile within the search even at maximum charge range.
        val radius = RANGE + 1
        return (-radius..radius).asSequence().flatMap { x ->
            (-radius..radius).asSequence().map { z -> destination.transform(x, z) }
        }.filter(::isOpen).minByOrNull { distanceSquared(destination, it) }
    }

    private fun distanceSquared(first: Tile, second: Tile): Int {
        val dx = first.x - second.x
        val dz = first.z - second.z
        return dx * dx + dz * dz
    }

    private fun react(target: Pawn) {
        when (target) {
            is Player -> target.animate(Animation.EMOTE_PANIC)
            is Npc -> if (target.id in NormalNpcList) {
                target.forceChat("Aaah!")
                target.animate(if (NormalNpcList.usesHumanPanic(target.id)) Animation.EMOTE_PANIC else CombatConfigs.getBlockAnimation(target))
            }
        }
    }
}
