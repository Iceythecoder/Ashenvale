package org.alter.plugins.content.areas.lumbridge

import net.rsprot.protocol.game.outgoing.varp.VarpLarge
import org.alter.api.cfg.Animation
import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.game.info.NpcInfo
import org.alter.game.model.Direction
import org.alter.game.model.LockState
import org.alter.game.model.Tile
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.instance.InstancedMap
import org.alter.game.model.move.MovementQueue.StepType
import org.alter.game.model.move.hasMoveDestination
import org.alter.game.model.move.stopMovement
import org.alter.game.model.move.walkTo
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.queue.TaskPriority
import org.alter.game.model.timer.TimerKey
import org.alter.plugins.content.areas.lumbridge.spawns.CourtyardNpc
import org.alter.rscm.RSCM.getRSCM

internal object LumbridgeCastleGuards {
    val updateTimer = TimerKey()
    private const val HIGHLIGHT_VARP = 4640
    private const val TRIGGER_HIGHLIGHT = 0x60000000
    private const val TRAPDOOR_HIGHLIGHT = 0x70000000
    private val progress = AttributeKey<Progress>()
    private val guideId by lazy { getRSCM(CourtyardNpc.GUIDE.npc) }
    private val guardId by lazy { getRSCM("npc.hobgoblin") }
    private val destinations = listOf(
        Triple(30, 34, Direction.EAST),
        Triple(31, 27, Direction.NORTH),
        Triple(26, 32, Direction.SOUTH),
    )

    private enum class Phase { COURTYARD, VICTORY, MARCH, WAIT_FIRST, INTRO, FIGHT, COMPLETE }

    private class Progress(val map: InstancedMap, val courtyard: MutableSet<Npc>) {
        var phase = Phase.COURTYARD
        val guards = mutableListOf<Npc>()
        var guardIndex = 0
        var dialogueRunning = false
        var firstTriggered = false
        var highlight = 0
    }

    fun register(player: Player, map: InstancedMap, goblins: List<Npc>) {
        player.attr[progress] = Progress(map, goblins.toMutableSet())
        player.timers[updateTimer] = 1
    }

    fun reaction(player: Player, map: InstancedMap): Reaction = when (player.attr[progress]?.takeIf { it.map === map }?.phase) {
        null, Phase.COURTYARD -> Reaction.PANIC
        Phase.VICTORY -> Reaction.CALM
        else -> Reaction.CHEER
    }

    enum class Reaction { PANIC, CALM, CHEER }

    fun canEnterCellar(player: Player, map: InstancedMap): Boolean =
        player.attr[progress]?.let { it.map === map && it.phase == Phase.COMPLETE } == true

    fun onDeath(npc: Npc) {
        val player = npc.owner ?: return
        val state = player.attr[progress] ?: return
        when (state.phase) {
            Phase.COURTYARD -> {
                if (!state.courtyard.remove(npc) || state.courtyard.isNotEmpty()) return
                state.phase = Phase.VICTORY
                LumbridgeInstance.refreshCourtyardReaction(player, state.map)
            }
            Phase.FIGHT -> {
                if (state.guards.getOrNull(state.guardIndex) !== npc) return
                state.guardIndex++
                state.phase = if (state.guardIndex == destinations.size) Phase.COMPLETE else Phase.INTRO
            }
            else -> return
        }
        update(player)
    }

    fun update(player: Player) {
        val state = player.attr[progress] ?: return
        val activeMap = player.world.instanceAllocator.getMap(state.map.area.bottomLeft)
        if (activeMap !== state.map) {
            showHighlight(player, state, 0)
            player.attr.remove(progress)
            player.timers.remove(updateTimer)
            return
        }
        player.timers[updateTimer] = 1
        if (!state.map.area.contains(player.tile)) {
            showHighlight(player, state, 0)
            return
        }

        if (state.phase == Phase.MARCH || state.phase == Phase.WAIT_FIRST) {
            val trigger = state.map.area.bottomLeft.transform(33, 35)
            val south = trigger.transform(0, -1)
            state.firstTriggered = state.firstTriggered ||
                player.tile == trigger || player.tile == south ||
                player.lastWalkStep == trigger || player.lastWalkStep == south
            showHighlight(player, state, if (state.firstTriggered) 0 else marker(TRIGGER_HIGHLIGHT, trigger))
        } else if (state.phase == Phase.COMPLETE) {
            val trapdoor = state.map.area.bottomLeft.transform(25, 32)
            showHighlight(player, state, marker(TRAPDOOR_HIGHLIGHT, trapdoor))
        }
        if (state.dialogueRunning || !player.lock.canMove()) return
        when (state.phase) {
            Phase.VICTORY -> victory(player, state)
            Phase.MARCH -> advanceMarch(player, state)
            Phase.WAIT_FIRST -> if (state.firstTriggered) guardDialogue(player, state)
            Phase.INTRO -> guardDialogue(player, state)
            else -> Unit
        }
    }

    private fun marker(kind: Int, tile: Tile): Int = kind or (tile.x shl 14) or tile.z

    private fun showHighlight(player: Player, state: Progress, marker: Int) {
        if (state.highlight == marker) return
        state.highlight = marker
        player.write(VarpLarge(HIGHLIGHT_VARP, marker))
    }

    private fun victory(player: Player, state: Progress) = scene(player, state) {
        chatNpc(player, "You did it! All six goblins have been defeated, and we're safe thanks to you! But this invasion isn't over yet.", guideId, Animation.CHAT_HAPPY2)
        chatNpc(player, "The Infantry Commander mentioned that the Goblin King is feasting on our supplies in the cellar. Head down there and defeat him before he causes any more trouble!", guideId, Animation.CHAT_NEUTRAL3)
        chatPlayer(player, "Leave it to me. It's time to put an end to the Goblin King's feast!", Animation.CHAT_HAPPY3)
        state.phase = Phase.MARCH
        LumbridgeInstance.refreshCourtyardReaction(player, state.map)
        advanceMarch(player, state)
    }

    private fun advanceMarch(player: Player, state: Progress) {
        val world = player.world
        val origin = state.map.area.bottomLeft
        if (state.guards.size < destinations.size) {
            val (x, z) = destinations[state.guards.size]
            val guard = Npc(player, guardId, origin.transform(x, z), world)
            guard.tile = origin.transform(20, 30)
            guard.attackableOverride = false
            guard.lock = LockState.FULL
            guard.setActive(true)
            if (!world.spawn(guard)) return
            guard.respawns = false
            NpcInfo(guard).setAllOpsInvisible()
            state.guards.add(guard)
            march(guard, state.guards.lastIndex)
        }
        for ((index, guard) in state.guards.withIndex()) {
            if (guard.tile.sameAs(guard.spawnTile)) {
                val direction = destinations[index].third
                guard.lastFacingDirection = direction
                guard.faceTile(guard.tile.step(direction), instant = true)
            } else if (!guard.hasMoveDestination()) {
                march(guard, index)
            }
        }
        if (state.guards.size == destinations.size && state.guards.all { it.tile.sameAs(it.spawnTile) }) {
            state.phase = Phase.WAIT_FIRST
        }
    }

    private fun march(guard: Npc, index: Int) {
        guard.walkTo(guard.spawnTile, if (index == 0) StepType.FAST_WALK else StepType.FORCED_WALK)
    }

    private fun guardDialogue(player: Player, state: Progress) = scene(player, state) {
        when (state.guardIndex) {
            0 -> {
                chatNpc(player, "Oi! Human not supposed to be here! King gave me orders to guard this hall. Nobody gets past me!", guardId, Animation.CHAT_ANGRY2)
                chatPlayer(player, "Your friends outside said something similar. It didn't end well for them.", Animation.CHAT_HAPPY3)
                chatNpc(player, "Stupid little goblins! Me much stronger! Me smash you!", guardId, Animation.CHAT_ANGRY4)
            }
            1 -> {
                chatNpc(player, "How you get here?! Other guard supposed to stop humans!", guardId, Animation.CHAT_SUSPICIOUS3)
                chatPlayer(player, "He's a little occupied with lying on the floor. Now, step aside.", Animation.CHAT_HAPPY3)
                chatNpc(player, "Nobody goes through this door! King promised me big feast if me keep humans away!", guardId, Animation.CHAT_ANGRY3)
            }
            2 -> {
                chatNpc(player, "STOP! King eating downstairs! Nobody allowed to disturb royal feast!", guardId, Animation.CHAT_ANGRY4)
                chatPlayer(player, "How thoughtful of him to leave you up here with an empty stomach.", Animation.CHAT_SUSPICIOUS2)
                chatNpc(player, "Me been guarding ladder all day! Not even one piece of bread for me!", guardId, Animation.CHAT_ANGRY1)
                chatPlayer(player, "Step aside and I'll have a word with your king about that.", Animation.CHAT_HAPPY3)
                chatNpc(player, "No! King promised me leftovers! Me not letting human ruin feast!", guardId, Animation.CHAT_ANGRY3)
            }
        }
        val guard = state.guards[state.guardIndex]
        guard.attackableOverride = null
        guard.unlock()
        NpcInfo(guard).setAllOpsVisible()
        state.phase = Phase.FIGHT
        guard.attack(player)
    }

    private fun scene(player: Player, state: Progress, dialogue: suspend QueueTask.() -> Unit) {
        state.dialogueRunning = true
        player.queue(TaskPriority.STRONG) {
            val priorLock = player.lock
            finishAction = {
                state.dialogueRunning = false
                if (player.lock == LockState.FULL_WITH_LOGOUT) player.lock = priorLock
            }
            if (!state.map.area.contains(player.tile)) return@queue
            player.stopMovement()
            player.lock = LockState.FULL_WITH_LOGOUT
            dialogue()
        }
    }
}
