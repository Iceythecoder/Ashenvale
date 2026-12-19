package org.alter.plugins.content.combat

import org.alter.api.EquipmentType
import org.alter.api.ext.*
import org.alter.game.Server
import org.alter.game.model.Direction
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.attr.COMBAT_TARGET_FOCUS_ATTR
import org.alter.game.model.attr.FACING_PAWN_ATTR
import org.alter.game.model.attr.INTERACTING_PLAYER_ATTR
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.move.MovementQueue.StepType
import org.alter.game.model.move.hasMoveDestination
import org.alter.game.model.move.stopMovement
import org.alter.game.model.move.walkRoute
import org.alter.game.model.queue.QueueTask
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.specialattack.SpecialAttacks
import org.alter.plugins.content.combat.strategy.MeleeCombatStrategy
import org.alter.plugins.content.interfaces.attack.StaffAutocast
import org.alter.plugins.content.interfaces.attack.AttackTab
import java.util.*

class CombatPlugin(
    r: PluginRepository,
    world: World,
    server: Server
) : KotlinPlugin(r, world, server) {

    init {
        onGlobalNpcSpawn { NormalNpcLeash.onSpawn(npc) }
        onTimer(NormalNpcLeash.monitor) { NormalNpcLeash.check(npc) }
        setCombatTargetCondition(NormalNpcCombat::canTarget)
        setCombatLogic {
            val attacker = pawn
            pawn.attr[COMBAT_TARGET_FOCUS_ATTR]?.get()?.let { target ->
                pawn.facePawn(target)
                if (attacker is Player && target is Npc) NormalNpcCombat.engageMovingNpc(attacker, target)
            }
            pawn.queue {
                while (true) {
                    // @TODO Npc can follow player up to 16 tiles from spawn point, some npc will have exceptional range so property for overwrite should be added.
                    if (!cycle(pawn, this)) {
                        break
                    }
                    wait(1)
                }
            }
        }

        onPlayerOption("Attack") {
            val target = pawn.attr[INTERACTING_PLAYER_ATTR]?.get() ?: return@onPlayerOption
            player.attack(target)
        }
    }

    /**
     * @TODO Bigger creatures seem to have bugged range + their route finding sucks due to conditions given.
     */
    suspend fun cycle(pawn: Pawn, queue: QueueTask): Boolean {
        val target = pawn.getCombatTarget() ?: return false
        if (pawn is Player && OffensiveCharge.tryCharge(pawn, target)) return false
        if (pawn is Player && !pawn.attr.has(Combat.MANUAL_CAST)) {
            val spell = StaffAutocast.selectedSpell(pawn)
            if (spell == null) pawn.attr.remove(Combat.CASTING_SPELL) else pawn.attr[Combat.CASTING_SPELL] = spell
        }
        val strategy = CombatConfigs.getCombatStrategy(pawn)
        val adjacentOnly = Combat.requiresAdjacentAttackTile(pawn, strategy)
        var routeLogic = 1
        if (target != pawn.attr[FACING_PAWN_ATTR]?.get()) {
            return false
        }
        if (!NormalNpcCombat.canTarget(pawn, target) || adjacentOnly && !Combat.canEngage(pawn, target)) {
            Combat.reset(pawn)
            pawn.resetFacePawn()
            return false
        }
        if (handleNormalNpcOverlap(pawn, target)) {
            return true
        }
        if (pawn is Npc && !adjacentOnly) {
            routeLogic = pawn.routeLogic
        }
        var reached = if (adjacentOnly) Combat.hasAdjacentAttackTile(pawn, target) else world.reachStrategy.reached(
            flags = world.collision,
            level = pawn.tile.height,
            srcX = pawn.tile.x ,
            srcZ = pawn.tile.z,
            destX = target.tile.x,
            destZ = target.tile.z,
            destWidth = target.getSize(),
            destLength = target.getSize(),
            srcSize = pawn.getSize(),
            locShape = -2
        )
        if (!reached) {
            when (routeLogic) {
                1 -> {
                    val route = world.smartRouteFinder.findRoute(
                        level = pawn.tile.height,
                        srcX = pawn.tile.x,
                        srcZ = pawn.tile.z,
                        destX = target.tile.x,
                        destZ = target.tile.z,
                        locShape = -2,
                        destWidth = target.getSize(),
                        destLength = target.getSize()
                    )
                    pawn.walkRoute(route, StepType.NORMAL)
                }
                0 -> {
                    val route = LinkedList<Tile>()
                    val destination = world.dumbRouteFinder.naiveDestination(
                        sourceX = pawn.tile.x,
                        sourceZ = pawn.tile.z,
                        sourceWidth = pawn.getSize(),
                        sourceLength = pawn.getSize(),
                        targetX = target.tile.x,
                        targetZ = target.tile.z,
                        targetWidth = target.getSize(),
                        targetLength = target.getSize()
                    )
                    val dx = destination.x - pawn.tile.x
                    val dz = destination.z - pawn.tile.z
                    // Try diagonal move (both x and z)
                    val diagonalMove = Tile(pawn.tile.x + dx.coerceIn(-1, 1), pawn.tile.z + dz.coerceIn(-1, 1))
                    if (!world.canTraverse(pawn.tile, Direction.between(pawn.tile, diagonalMove), pawn, pawn.getSize())) {
                        // If diagonal blocked, try horizontal (east/west)
                        val horizontalMove = Tile(pawn.tile.x + dx.coerceIn(-1, 1), pawn.tile.z)
                        if (!world.canTraverse(pawn.tile, Direction.between(pawn.tile, horizontalMove), pawn, pawn.getSize())) {
                            // If horizontal blocked, try vertical (north/south)
                            val verticalMove = Tile(pawn.tile.x, pawn.tile.z + dz.coerceIn(-1, 1))
                            if (world.canTraverse(pawn.tile, Direction.between(pawn.tile, verticalMove), pawn, pawn.getSize())) {
                                route.add(verticalMove)
                            }
                        } else {
                            route.add(horizontalMove)
                        }
                    } else {
                        route.add(diagonalMove)
                    }
                    if (route.isEmpty()) {
                        pawn.forceChat("Broke")
                        return true
                    }
                    pawn.walkRoute(route, stepType = StepType.NORMAL)
                }
            }
        }
        if (adjacentOnly) {
            if (!reached) return true
            pawn.stopMovement()
        } else if (pawn.tile.getDistance(target.tile) <= strategy.getAttackRange(pawn) + target.getSize()) {
            reached = true
            pawn.stopMovement()
        }
        while (pawn.hasMoveDestination() || !reached) {
            queue.wait(1)
            if (!target.isAlive()) {
                return false
            }
            return cycle(pawn, queue)
        }
        if (!Combat.canEngage(pawn, target)) {
            Combat.reset(pawn)
            pawn.resetFacePawn()
            return false
        }
        if (!pawn.lock.canAttack()) {
            Combat.reset(pawn)
            return false
        }
        if (pawn is Player) {
            pawn.setVarp(Combat.PRIORITY_PID_VARP, target.index)
        }
        if (target != pawn.attr[FACING_PAWN_ATTR]?.get()) {
            return false
        }
        if (Combat.isAttackDelayReady(pawn)) {
            if (Combat.canAttack(pawn, target, strategy)) {
                if (pawn is Player && strategy === MeleeCombatStrategy && RapidStrike.burst(pawn, target)) {
                    Combat.postAttack(pawn, target)
                    return true
                }
                if (pawn is Player && AttackTab.isSpecialEnabled(pawn) && pawn.getEquipment(EquipmentType.WEAPON) != null) {
                    AttackTab.disableSpecial(pawn)
                    if (SpecialAttacks.execute(pawn, target, world)) {
                        Combat.postAttack(pawn, target)
                        return true
                    }
                    pawn.message("You don't have enough power left.")
                }
                strategy.attack(pawn, target)
                Combat.postAttack(pawn, target)
            } else {
                Combat.reset(pawn)
                return false
            }
        }
        return true
    }

    private fun handleNormalNpcOverlap(pawn: Pawn, target: Pawn): Boolean {
        val npc: Npc
        val player: Player
        when {
            pawn is Npc && target is Player -> {
                npc = pawn
                player = target
            }
            pawn is Player && target is Npc -> {
                npc = target
                player = pawn
            }
            else -> return false
        }
        if (npc.id !in NormalNpcList || !overlaps(npc.tile, npc.getSize(), player)) return false
        if (!Combat.canEngage(pawn, target)) return false

        // A retaliating NPC moves on its own turn. An idle one can move when first attacked.
        if (pawn === npc || npc.getCombatTarget() == null) {
            stepAside(npc, player)
        }
        return true
    }

    private fun stepAside(npc: Npc, player: Player) {
        if (!npc.lock.canMove()) return
        val size = npc.getSize()
        val destination = Direction.NESW.firstNotNullOfOrNull { direction ->
            val tile = npc.tile.step(direction)
            tile.takeIf {
                !overlaps(tile, size, player) &&
                    world.canTraverse(npc.tile, direction, npc, size) &&
                    world.players.none { overlaps(tile, size, it) } &&
                    world.npcs.none { it !== npc && overlaps(tile, size, it) }
            }
        } ?: return
        npc.walkRoute(ArrayDeque(listOf(destination)), StepType.NORMAL)
    }

    private fun overlaps(tile: Tile, size: Int, other: Pawn): Boolean {
        val otherTile = other.tile
        val otherSize = other.getSize()
        return tile.height == otherTile.height &&
            tile.x < otherTile.x + otherSize && otherTile.x < tile.x + size &&
            tile.z < otherTile.z + otherSize && otherTile.z < tile.z + size
    }
}
