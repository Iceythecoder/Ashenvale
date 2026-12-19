package org.alter.plugins.content.areas.draynor

import org.alter.api.Skills
import org.alter.api.ext.getCommandArgs
import org.alter.api.ext.message
import org.alter.api.ext.npc
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.LockState
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.instance.InstancedMap
import org.alter.game.model.instance.InstancedMapConfiguration
import org.alter.game.model.move.MovementQueue.StepType
import org.alter.game.model.move.hasMoveDestination
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.stopMovement
import org.alter.game.model.move.walkRoute
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.areas.lumbridge.spawns.WizardsTowerVampyresPlugin
import org.alter.plugins.content.combat.Combat
import org.alter.plugins.content.combat.getCombatTarget
import org.alter.rscm.RSCM.getRSCM

class DraynorSurvivalPlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    private val parties = mutableMapOf<Player, MutableSet<Player>>()
    private val invitations = mutableMapOf<Player, Player>()
    private val runs = mutableSetOf<Run>()
    private val membership = mutableMapOf<Player, Run>()
    private val npcRuns = mutableMapOf<Npc, Run>()

    init {
        onCommand("manorsurvival", description = "Start Draynor Manor Survival alone or with your party") { start(player) }
        onCommand("manorinvite", description = "Invite a player to your Manor Survival party") {
            invite(player, player.getCommandArgs().joinToString(" "))
        }
        onCommand("manoraccept", description = "Accept your latest Manor Survival invitation") { accept(player) }
        onCommand("manorready", description = "Ready up for the next Manor Survival wave") {
            membership[player]?.ready(player)
        }
        onCommand("manorleave", description = "Leave Draynor Manor Survival or its lobby") { leave(player) }
        onLogout { leave(player, move = false) }
        onPlayerPreDeath { membership[player]?.down(player) }
        onPlayerDeath { membership[player]?.deathFinished(player) }
        onAnyNpcDeath {
            npcRuns.remove(npc)?.enemies?.remove(npc)
        }
        onWorldInit {
            world.queue {
                while (true) {
                    wait(1)
                    for (run in runs.toList()) run.tick()
                }
            }
        }
    }

    private fun invite(leader: Player, name: String) {
        val target = world.getPlayerForName(name)
        if (target == null || target === leader || !target.isOnline) {
            leader.message("Usage: ::manorinvite <online player name>")
            return
        }
        if (leader in membership || target in membership || parties.values.any { it.contains(leader) } ||
            target in parties || parties.values.any { it.contains(target) } ||
            (parties[leader]?.size ?: 0) >= MAX_PARTY - 1
        ) {
            leader.message("That invitation can't be sent. A Manor Survival party can hold up to three players.")
            return
        }
        invitations[target] = leader
        leader.message("Invited ${target.username} to Manor Survival.")
        target.message("${leader.username} invited you to Manor Survival. Type ::manoraccept to join.")
    }

    private fun accept(player: Player) {
        val leader = invitations.remove(player)
        if (leader == null || !leader.isOnline || leader in membership || player in membership ||
            player in parties || parties.values.any { player in it || leader in it }
        ) {
            player.message("You have no available Manor Survival invitation.")
            return
        }
        val party = parties.getOrPut(leader) { linkedSetOf() }
        if (party.size >= MAX_PARTY - 1) {
            player.message("That Manor Survival party is full.")
            return
        }
        party += player
        leader.message("${player.username} joined. Type ::manorsurvival when your party is ready.")
        player.message("You joined ${leader.username}'s Manor Survival party.")
    }

    private fun start(leader: Player) {
        if (parties.values.any { leader in it }) {
            leader.message("Only your Manor Survival party leader can start the run.")
            return
        }
        val party = listOf(leader) + parties[leader].orEmpty()
        if (party.any { !it.isOnline || !it.isAlive() || it.isLocked() || it in membership ||
                it.getCombatTarget()?.isAlive() == true || it.timers.has(ACTIVE_COMBAT_TIMER) ||
                world.instanceAllocator.getMap(it.tile) != null }) {
            leader.message("Everyone must be online, out of combat and outside other instances.")
            return
        }
        val configuration = InstancedMapConfiguration.Builder().setExitTile(DraynorSurvivalArena.exit).build()
        val map = world.instanceAllocator.allocate(world, DraynorSurvivalArena.chunks, configuration)
        if (map == null) {
            leader.message("There is no free Manor Survival instance right now.")
            return
        }
        DraynorSurvivalArena.prepare(world, map)
        parties.remove(leader)
        invitations.entries.removeIf { it.key in party || it.value in party }
        val run = Run(map, party)
        runs += run
        for (player in party) {
            membership[player] = run
            player.attr[healingParty] = { run.members.filterValues { it == Status.ACTIVE }.keys.toList() }
            run.relocate(player, DraynorSurvivalArena.translate(map, DraynorSurvivalArena.entry))
        }
        run.announce("Draynor Manor Survival begins. Wave 1 in 15 seconds. Type ::manorready to start early.")
    }

    private fun leave(player: Player, move: Boolean = true, announceDeparture: Boolean = true) {
        val run = membership.remove(player)
        if (run != null) {
            player.attr.remove(healingParty)
            val status = run.members.remove(player)
            run.readied.remove(player)
            if (status == Status.SPECTATING) player.unlock()
            if (move && player.isAlive()) run.relocate(player, run.map.exitTile)
            if (announceDeparture) run.announce("${player.username} left the run. Wave scaling stays at the starting party size.")
            return
        }
        parties.remove(player)?.forEach { it.message("Your Manor Survival lobby closed.") }
        parties.values.forEach { it.remove(player) }
        parties.entries.removeIf { it.value.isEmpty() }
        invitations.entries.removeIf { it.key === player || it.value === player }
        if (move) player.message("You left the Manor Survival lobby.")
    }

    private enum class Status { ACTIVE, DYING, SPECTATING }
    private enum class Enemy(val npc: String) {
        JUVENILE(WizardsTowerVampyresPlugin.JUVENILE),
        FERAL(WizardsTowerVampyresPlugin.FERAL),
        TANK("npc.vampyre_tank"),
    }

    private data class Wave(val juveniles: Int, val ferals: Int, val tanks: Int, val spawnSeconds: Int) {
        fun enemies(players: Int): List<Enemy> {
            val solo = juveniles + ferals + tanks
            val total = when (players) {
                2 -> (solo * 3 + 1) / 2
                3 -> solo * 2
                else -> solo
            }
            val extra = total - solo
            return buildList {
                repeat(juveniles + (extra + 1) / 2) { add(Enemy.JUVENILE) }
                repeat(ferals + extra / 2) { add(if (ferals == 0) Enemy.JUVENILE else Enemy.FERAL) }
                shuffle()
                repeat(tanks) { index -> add(index * total / tanks, Enemy.TANK) }
            }
        }
    }

    private inner class Run(val map: InstancedMap, party: List<Player>) {
        private val size = party.size
        val members = party.associateWithTo(linkedMapOf()) { Status.ACTIVE }
        val readied = mutableSetOf<Player>()
        val enemies = linkedMapOf<Npc, Enemy>()
        private val pending = ArrayDeque<Enemy>()
        private val staged = mutableSetOf<Npc>()
        private var wave = 0
        private var intermission = true
        private var remaining = seconds(15)
        private var elapsedWaveTicks = 0
        private var waveSpawnCount = 0
        private var approachIndex = 0

        fun announce(message: String) = members.keys.forEach { it.message(message) }

        fun relocate(player: Player, tile: Tile) {
            Combat.reset(player)
            player.stopMovement()
            player.clearHits()
            player.lastKnownRegionBase = null
            player.moveTo(tile)
        }

        fun ready(player: Player) {
            if (intermission && members[player] == Status.ACTIVE && readied.add(player)) {
                announce("${player.username} is ready for wave ${wave + 1}.")
            }
        }

        fun down(player: Player) {
            if (members[player] == Status.ACTIVE) {
                members[player] = Status.DYING
                announce("${player.username} is down.")
            }
        }

        fun deathFinished(player: Player) {
            if (members[player] != Status.DYING) return
            members[player] = Status.SPECTATING
            if (intermission) {
                revive(player)
            } else {
                relocate(player, DraynorSurvivalArena.translate(map, DraynorSurvivalArena.spectator))
                player.lock = LockState.FULL_WITH_LOGOUT
                player.message("Spectating. You will rejoin when your party clears this wave.")
            }
        }

        private fun revive(player: Player) {
            members[player] = Status.ACTIVE
            player.unlock()
            relocate(player, DraynorSurvivalArena.translate(map, DraynorSurvivalArena.entry))
            player.message("Your party cleared the wave. You're back in the fight.")
        }

        fun tick() {
            enemies.keys.removeIf { npc ->
                if (npc.isSpawned()) false else {
                    npcRuns.remove(npc)
                    true
                }
            }
            staged.retainAll(enemies.keys)
            for ((player, status) in members.toMap()) {
                if (!player.isOnline || (status == Status.ACTIVE && !DraynorSurvivalArena.combatTile(map, player.tile))) {
                    leave(player, move = false)
                }
            }
            val active = members.filter { (player, status) -> status == Status.ACTIVE && player.isAlive() }.keys
            if (active.isEmpty()) {
                finish("Your party was defeated. Waves cleared: ${if (intermission) wave else (wave - 1).coerceAtLeast(0)}.")
                return
            }
            if (intermission) {
                if ((--remaining <= 0 || readied.containsAll(active)) && Status.DYING !in members.values) beginWave()
                return
            }
            if (pending.isEmpty() && enemies.isEmpty()) {
                clearWave()
                return
            }
            elapsedWaveTicks++
            if (pending.isNotEmpty()) {
                val spawned = waveSpawnCount - pending.size
                val first = seconds(2)
                val last = seconds(WAVES[wave - 1].spawnSeconds)
                val nextSpawnTick = first + spawned * (last - first) / (waveSpawnCount - 1)
                if (elapsedWaveTicks >= nextSpawnTick) spawnNext()
            }
            for (npc in enemies.keys) {
                if (!npc.isAlive()) continue
                if (npc in staged) {
                    val goal = DraynorSurvivalArena.translate(map, DraynorSurvivalArena.frontHall)
                    if (npc.tile.getDistance(goal) > 1 && npc.getCombatTarget() == null && npc.hasMoveDestination()) continue
                    staged.remove(npc)
                }
                if (npc.getCombatTarget() !in active) {
                    val target = active.minByOrNull { it.tile.getDistance(npc.tile) } ?: continue
                    npc.attack(target)
                }
            }
        }

        private fun beginWave() {
            wave++
            intermission = false
            readied.clear()
            pending.addAll(WAVES[wave - 1].enemies(size))
            waveSpawnCount = pending.size
            elapsedWaveTicks = 0
            approachIndex = wave - 1
            announce("Wave $wave/10: ${pending.size} vampyres will approach from the grounds over the next ${WAVES[wave - 1].spawnSeconds} seconds.")
        }

        private fun spawnNext() {
            val kind = pending.first()
            val approaches = DraynorSurvivalArena.approaches
            val approach = approaches[approachIndex % approaches.size]
            val spawn = DraynorSurvivalArena.translate(map, approach.spawn)
            if (enemies.keys.any { it.isAlive() && it.tile == spawn }) {
                approachIndex++
                return
            }
            val npc = Npc(getRSCM(kind.npc), spawn, world)
            npc.attr[WAVE_ENEMY] = true
            npc.setActive(true)
            if (!world.spawn(npc)) return
            npc.respawns = false
            npc.movementLeash = null
            npc.movementArea = { DraynorSurvivalArena.combatTile(map, it) }
            if (kind != Enemy.TANK) WizardsTowerVampyresPlugin.configureCombat(npc, kind == Enemy.FERAL)
            npc.combatDef = npc.combatDef.copy(LootTables = null)
            pending.removeFirst()
            enemies[npc] = kind
            npcRuns[npc] = this
            val goal = DraynorSurvivalArena.translate(map, DraynorSurvivalArena.frontHall)
            val route = world.smartRouteFinder.findRoute(
                level = 0, srcX = spawn.x, srcZ = spawn.z, destX = goal.x, destZ = goal.z, srcSize = npc.getSize(),
            )
            if (route.success) {
                staged += npc
                npc.walkRoute(route, StepType.FAST_WALK)
            }
            announce("A vampyre approaches from the ${approach.name}.")
            approachIndex++
        }

        private fun clearWave() {
            announce("Wave $wave cleared.")
            if (wave == WAVES.size) {
                finish("Draynor Manor Survival complete! You survived all ten waves.")
                return
            }
            intermission = true
            remaining = seconds(15)
            members.filterValues { it == Status.SPECTATING }.keys.toList().forEach(::revive)
            if (wave == 5) {
                members.keys.filter { it.isAlive() }.forEach { player ->
                    val skills = player.getSkills()
                    player.setCurrentHp(maxOf(player.getCurrentHp(), minOf(player.getMaxHp(), player.getCurrentHp() + 12)))
                    val prayer = skills.getCurrentLevel(Skills.PRAYER)
                    skills.setCurrentLevel(Skills.PRAYER, maxOf(prayer, minOf(skills.getBaseLevel(Skills.PRAYER), prayer + 6)))
                }
                announce("Mid-run restock: recovered up to 12 hitpoints and 6 prayer points.")
            }
            announce("Next wave in 15 seconds. Type ::manorready to start early.")
        }

        private fun finish(result: String) {
            announce(result)
            runs.remove(this)
            for (npc in enemies.keys) {
                npcRuns.remove(npc)
                npc.interruptQueues()
                world.remove(npc)
            }
            for (player in members.keys.toList()) leave(player, announceDeparture = false)
        }
    }

    private fun seconds(seconds: Int) = (seconds * 1000 + world.gameContext.cycleTime - 1) / world.gameContext.cycleTime

    companion object {
        private val healingParty = AttributeKey<() -> List<Player>>()
        internal fun healingParty(player: Player): List<Player>? = player.attr[healingParty]?.invoke()
        internal val WAVE_ENEMY = AttributeKey<Boolean>()
        private const val MAX_PARTY = 3
        private val WAVES = listOf(
            Wave(3, 0, 0, 30), Wave(4, 1, 0, 40), Wave(4, 2, 0, 50), Wave(5, 3, 0, 60), Wave(4, 3, 1, 75),
            Wave(5, 4, 1, 95), Wave(4, 6, 1, 115), Wave(5, 5, 2, 135), Wave(4, 7, 2, 155), Wave(6, 7, 3, 185),
        )
    }
}
