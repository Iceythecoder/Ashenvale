package org.alter.game.model.move

import org.alter.game.info.NpcInfo
import org.alter.game.info.PlayerInfo
import org.alter.game.model.Direction
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.attr.FACING_PAWN_ATTR
import org.alter.game.model.entity.Npc
import org.alter.game.model.move.MovementQueue.Step
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.rsmod.routefinder.RouteFinding
import org.rsmod.routefinder.collision.CollisionStrategy
import java.util.*
import kotlin.math.abs
import kotlin.math.sign

/**
 * Responsible for handling a queue of [Step]s for a [Pawn].
 *
 * @author Tom <rspsmods@gmail.com>
 */
class MovementQueue(val pawn: Pawn) {
    /**
     * A [Deque] of steps.
     */
    private val steps: Deque<Step> = ArrayDeque()
    private var longerFastWalk = false
    private var mountedStepRemainder = 0

    /**
     * If any step is queued.
     */
    fun hasDestination(): Boolean = steps.isNotEmpty()

    /**
     * Get the last tile in our [steps] without removing it.
     */
    fun peekLast(): Tile? = peekLastStep()?.tile

    fun peekLastStep(): Step? = if (steps.isNotEmpty()) steps.peekLast() else null

    fun clear() {
        steps.clear()
        longerFastWalk = false
    }

    fun addStep(
        step: Tile,
        type: StepType,
    ) {
        val current = if (steps.any()) steps.peekLast().tile else pawn.tile
        addStep(current, step, type)
    }

    /**
     * @TODO
     */
    fun nextStep(step: Tile): Step? {
        if (!this.hasDestination()) return null
        // val current = if (steps.any()) steps.peekLast().tile else pawn.tile
        val curX = pawn.tile.x
        val curY = pawn.tile.z

        val destX = step.x
        val destY = step.z

        if (curX != destX || curY != destY) {
            val dx = (destX - curX).sign
            val dy = (destY - curY).sign
            // if (canStep(dx, dy)) return Step(curX + dx, curY + dy)
        }
        return null
    }


    fun canStep(tile: Tile,
                srcSize: Int = 1,
                collision: CollisionStrategy = CollisionStrategy.Normal
    ) = canStep(
        tile.x,
        tile.z,
        srcSize,
        collision
    )

    fun canStep(
        dx: Int,
        dy: Int,
        srcSize: Int = 1,
        collision: CollisionStrategy = CollisionStrategy.Normal
    ): Boolean {
        return pawn.world.stepValidator.canTravel(
            level = pawn.tile.height,
            x = pawn.tile.x,
            z = pawn.tile.z,
            offsetX = dx,
            offsetZ = dy,
            size = srcSize,
            collision = collision
        )
    }
    /**
     * @TODO Add support for crawling. And have rule-set implemented for npc travel
     */
    fun cycle() {
        pawn.lastWalkStep = null
        val slowed = pawn.timers.has(org.alter.game.model.timer.SPELL_MOVEMENT_SLOW)
        if (slowed && pawn.world.currentCycle % 2 == 0) return
        if (pawn.timers.has(org.alter.game.model.timer.OFFENSIVE_CHARGE_ROOT)) {
            clear()
            return
        }
        if (!slowed && pawn is Npc && steps.peek()?.type == StepType.FAST_WALK) {
            fastWalk(pawn)
            return
        }
        val rider = pawn as? Player
        val firstStep = steps.peek()?.type
        if (!slowed && rider != null && rider.ridingPet && (firstStep == StepType.NORMAL || firstStep == StepType.FORCED_RUN)) {
            mountedMove(rider)
            return
        }
        mountedStepRemainder = 0
        var next = steps.poll()
        val pathSize = steps.size
        if (next != null) {
            var tile = pawn.tile
            val tail = pawn.tile
            var walkDirection: Direction?
            var runDirection: Direction? = null
            walkDirection = Direction.between(tile, next.tile)
            if (walkDirection != Direction.NONE &&
                (pawn.world.canTraverse(tile, walkDirection, pawn))
            ) {
                tile = next.tile
                pawn.lastWalkStep = tile
                pawn.lastFacingDirection = walkDirection
                val running = !slowed &&
                    when (next.type) {
                        StepType.NORMAL -> pawn.isRunning()
                        StepType.FORCED_RUN -> true
                        StepType.FORCED_WALK -> false
                        StepType.FAST_WALK -> false
                    }
                if (running) {
                    next = steps.poll()
                    if (next != null) {
                        runDirection = Direction.between(tile, next.tile)
                        if (pawn.world.canTraverse(tile, runDirection, pawn)) {
                            tile = next.tile
                            pawn.lastFacingDirection = runDirection
                        } else {
                            clear()
                            runDirection = null
                        }
                    }
                }
            } else {
                walkDirection = null
                clear()
            }
            if (walkDirection != null && walkDirection != Direction.NONE) {
                pawn.steps = StepDirection(walkDirection, runDirection)
                pawn.tile = tile
                if (pawn is Player) {
                    PlayerInfo(pawn).setMoveSpeed(if (!slowed && pawn.isRunning() && pathSize > 0) MovementType.RUN else MovementType.WALK)
                }
                if (pawn.entityType.isNpc) {
                    pawn as Npc
                    NpcInfo(pawn).walk(tile.x - tail.x, tile.z - tail.z)
                }
            }
        }
    }

    private fun mountedMove(player: Player) {
        val start = player.tile
        val startInstance = player.world.instanceAllocator.getMap(start)
        val running = player.isRunning() || steps.peek()?.type == StepType.FORCED_RUN
        // Seven quarter-steps per walking tick, or fourteen per running tick.
        val quarterSteps = mountedStepRemainder + if (running) 14 else 7
        mountedStepRemainder = quarterSteps % 4
        var moved = 0
        for (i in 0 until quarterSteps / 4) {
            val next = steps.peek() ?: break
            if (next.type == StepType.FORCED_WALK || next.type == StepType.FAST_WALK) break
            val direction = Direction.between(player.tile, next.tile)
            if (direction == Direction.NONE || !player.world.canTraverse(player.tile, direction, player)) {
                clear()
                break
            }
            steps.remove()
            player.tile = next.tile
            player.lastWalkStep = next.tile
            player.lastFacingDirection = direction
            moved++
            if (next.tile.z >= 3520 || player.world.instanceAllocator.getMap(next.tile) !== startInstance) break
        }
        if (moved == 0) return
        val info = PlayerInfo(player)
        info.setMoveSpeed(if (moved > 1) MovementType.RUN else MovementType.WALK)
        if (moved > 2) {
            // The player update places the path head at the new tile. Interpolate from the old tile.
            info.info.setExactMove(
                deltaX1 = start.x - player.tile.x, deltaZ1 = start.z - player.tile.z, delay1 = 0,
                deltaX2 = 0, deltaZ2 = 0, delay2 = 30,
                angle = player.lastFacingDirection.angle,
            )
        }
    }

    private fun fastWalk(npc: Npc) {
        val start = npc.tile
        val budget = if (longerFastWalk) 3 else 2
        longerFastWalk = !longerFastWalk
        for (i in 0 until budget) {
            val step = steps.peek() ?: break
            if (step.type != StepType.FAST_WALK) break
            val direction = Direction.between(npc.tile, step.tile)
            if (direction == Direction.NONE || !npc.world.canTraverse(npc.tile, direction, npc)) {
                clear()
                break
            }
            steps.remove()
            npc.tile = step.tile
            npc.lastFacingDirection = direction
        }
        if (npc.tile != start) NpcInfo(npc).fastWalk(start, npc.tile)
    }
    private fun addStep(
        current: Tile,
        next: Tile,
        type: StepType,
    ) {
        var dx = next.x - current.x
        var dy = next.z - current.z
        val delta = Math.max(abs(dx), abs(dy))

        for (i in 0 until delta) {
            if (dx < 0) {
                dx++
            } else if (dx > 0) {
                dx--
            }

            if (dy < 0) {
                dy++
            } else if (dy > 0) {
                dy--
            }

            val step = next.transform(-dx, -dy)
            steps.add(Step(step, type))
        }
    }

    data class StepDirection(val walkDirection: Direction?, val runDirection: Direction?)

    data class Step(val tile: Tile, val type: StepType)

    enum class StepType {
        NORMAL,
        FORCED_WALK,
        FORCED_RUN,
        FAST_WALK,
    }
}
