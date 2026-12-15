package org.alter.plugins.content.areas.lumbridge

import dev.openrune.cache.CacheManager
import org.alter.api.cfg.Animation
import org.alter.api.ext.chatNpc
import org.alter.api.ext.chatPlayer
import org.alter.api.ext.message
import org.alter.api.ext.npc
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.Area
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.StaticObject
import org.alter.game.model.entity.Player
import org.alter.game.model.instance.InstancedChunkSet
import org.alter.game.model.instance.InstancedMap
import org.alter.game.model.instance.InstancedMapConfiguration
import org.alter.game.model.move.moveTo
import org.alter.game.model.queue.TaskPriority
import org.alter.game.model.timer.TimerKey
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.areas.lumbridge.spawns.CourtyardNpc
import org.alter.plugins.content.areas.lumbridge.npcs.ThosePeskyGoblins
import org.alter.plugins.content.interfaces.emotes.Emote
import org.alter.rscm.RSCM.getRSCM
import org.rsmod.routefinder.flag.CollisionFlag

class LumbridgeInstancePlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    init {
        onCommand("lumbinstance", description = "Enter the Lumbridge castle test instance") {
            LumbridgeInstance.enter(player)
        }
        onTimer(LumbridgeInstance.panicTimer) {
            LumbridgeInstance.repeatCourtyardReaction(npc)
        }
        onTimer(LumbridgeCastleGuards.updateTimer) { LumbridgeCastleGuards.update(player) }
        onAnyNpcDeath {
            LumbridgeCastleGuards.onDeath(npc)
            LumbridgeGoblinKing.onDeath(npc)
        }
        onLogin { LumbridgeDungeonCompletion.celebrateIfPending(player) }
        onGlobalItemPickup { LumbridgeGoblinKing.onRewardPickup(player) }
    }
}

internal object LumbridgeInstance {
    private const val PADDING = 16
    private val returnTile = Tile(3222, 3218)
    val panicTimer = TimerKey()
    private val panicDuration by lazy { CacheManager.getAnim(Emote.PANIC.anim).cycleLength.coerceAtLeast(1) }
    private val cheerDuration by lazy { CacheManager.getAnim(Emote.CHEER.anim).cycleLength.coerceAtLeast(1) }
    private val courtyardResidents = AttributeKey<List<Npc>>()

    private enum class Section(val source: Area, val walkable: Area) {
        CASTLE(Area(3200, 3200, 3231, 3231), Area(3204, 3207, 3229, 3229)),
        CELLAR(Area(3208, 9608, 3223, 9631), Area(3208, 9614, 3219, 9626));

        val savedMap = AttributeKey<InstancedMap>()
        val chunks = InstancedChunkSet.Builder().apply {
            for (x in source.bottomLeftX..source.topRightX step 8) {
                for (z in source.bottomLeftY..source.topRightY step 8) {
                    set((x - source.bottomLeftX + PADDING) / 8, (z - source.bottomLeftY + PADDING) / 8, copy = Tile(x, z))
                }
            }
        }.build()

        fun translate(map: InstancedMap, sourceTile: Tile): Tile =
            map.area.bottomLeft.transform(
                sourceTile.x - source.bottomLeftX + PADDING,
                sourceTile.z - source.bottomLeftY + PADDING,
            )
    }

    fun enter(player: Player) {
        if (moveToSection(player, Section.CASTLE, returnTile)) {
            ThosePeskyGoblins.grantInstanceAccess(player)
            showGuideWarning(player)
        }
    }

    fun showGuideWarning(player: Player): Boolean {
        val map = player.world.instanceAllocator.getMap(player.tile) ?: return false
        if (map.chunks !== Section.CASTLE.chunks) return false

        val guide = getRSCM(CourtyardNpc.GUIDE.npc)
        player.queue(TaskPriority.STRONG) {
            wait(1)
            if (!map.area.contains(player.tile)) return@queue
            chatNpc(
                player,
                "Disaster! Our scouts have reported that the Goblin King and his army have stormed Lumbridge Castle!",
                npc = guide,
                animation = Animation.CHAT_SHOCK4,
            )
            if (!map.area.contains(player.tile)) return@queue
            chatNpc(
                player,
                "Their spies have infiltrated the halls and their infantry is storming the castle walls!",
                npc = guide,
                animation = Animation.CHAT_WORRIED3,
            )
            if (!map.area.contains(player.tile)) return@queue
            chatPlayer(
                player,
                "A few goblins and their so-called king? Leave them to me. I'm ready!",
                animation = Animation.CHAT_HAPPY3,
            )
            if (map.area.contains(player.tile)) LumbridgeCourtyardEncounter.play(this, player, map)
        }
        return true
    }

    fun useCellarAccess(player: Player, goDown: Boolean): Boolean {
        val current = player.world.instanceAllocator.getMap(player.tile) ?: return false
        val source = if (goDown) Section.CASTLE else Section.CELLAR
        if (current.chunks !== source.chunks) return false
        if (goDown && !LumbridgeCastleGuards.canEnterCellar(player, current)) {
            player.message("Defeat the castle guards before going down to the cellar.")
            return true
        }

        if (goDown) {
            if (moveToSection(player, Section.CELLAR, LumbridgeGoblinKing.playerEntry)) {
                val cellar = checkNotNull(player.attr[Section.CELLAR.savedMap])
                LumbridgeGoblinKing.enter(player, cellar, Section.CELLAR.translate(cellar, LumbridgeGoblinKing.kingSpawn))
            }
        } else {
            moveToSection(player, Section.CASTLE, Tile(3210, 3216))
        }
        return true
    }

    private fun moveToSection(player: Player, section: Section, destination: Tile): Boolean {
        val world = player.world
        val allocator = world.instanceAllocator
        val existing = player.attr[section.savedMap]
        val map = if (existing != null && allocator.getMap(existing.area.bottomLeft) === existing) {
            existing
        } else {
            val config = InstancedMapConfiguration.Builder().setExitTile(returnTile).build()
            val created = allocator.allocate(world, section.chunks, config)
            if (created == null) {
                player.message("The Lumbridge instance is unavailable right now.")
                return false
            }
            prepareMap(world, created, section)
            if (section == Section.CASTLE) spawnCourtyard(player, created)
            player.attr[section.savedMap] = created
            created
        }
        player.lastKnownRegionBase = null
        player.moveTo(section.translate(map, destination))
        return true
    }

    private fun spawnCourtyard(player: Player, map: InstancedMap) {
        val world = player.world
        player.attr[courtyardResidents] = CourtyardNpc.entries.mapNotNull { resident ->
            val tile = Section.CASTLE.translate(map, resident.tile)
            val npc = Npc(player, getRSCM(resident.npc), tile, world)
            npc.lastFacingDirection = resident.direction
            npc.setActive(true)
            if (!world.spawn(npc)) return@mapNotNull null
            npc.timers[panicTimer] = 0
            npc
        }
    }

    fun refreshCourtyardReaction(player: Player, map: InstancedMap) {
        player.attr[courtyardResidents].orEmpty().filter { it.index >= 0 && map.area.contains(it.tile) }.forEach { npc ->
            if (LumbridgeCastleGuards.reaction(player, map) == LumbridgeCastleGuards.Reaction.CALM) npc.animate(-1)
            npc.timers[panicTimer] = 0
        }
    }

    fun repeatCourtyardReaction(npc: Npc) {
        val owner = npc.owner ?: return
        val map = npc.world.instanceAllocator.getMap(npc.tile) ?: return
        if (map === owner.attr[Section.CASTLE.savedMap] && map.area.contains(owner.tile)) {
            when (LumbridgeCastleGuards.reaction(owner, map)) {
                LumbridgeCastleGuards.Reaction.PANIC -> {
                    npc.animate(Emote.PANIC.anim)
                    npc.timers[panicTimer] = panicDuration
                }
                LumbridgeCastleGuards.Reaction.CHEER -> {
                    npc.animate(Emote.CHEER.anim)
                    npc.timers[panicTimer] = cheerDuration
                }
                LumbridgeCastleGuards.Reaction.CALM -> npc.timers[panicTimer] = 1
            }
        } else {
            npc.timers[panicTimer] = 1
        }
    }

    private fun prepareMap(world: World, map: InstancedMap, section: Section) {
        val source = section.source
        for (x in source.bottomLeftX..source.topRightX) {
            for (z in source.bottomLeftY..source.topRightY) {
                if (!section.walkable.contains(x, z)) {
                    val tile = section.translate(map, Tile(x, z))
                    world.collision.add(tile.x, tile.z, tile.height, CollisionFlag.BLOCK_WALK)
                }
            }
        }
        if (section == Section.CELLAR) {
            // Clear the shelf at the ladder landing and the chair in the King's footprint.
            world.getObject(section.translate(map, LumbridgeGoblinKing.playerEntry), type = 10)
                ?.takeIf { it.id == 15685 }?.let(world::remove)
            world.getObject(section.translate(map, Tile(3213, 9617)), type = 10)
                ?.takeIf { it.id == 1088 }?.let(world::remove)
            return
        }

        for (x in source.bottomLeftX..source.topRightX step 8) {
            for (z in source.bottomLeftY..source.topRightY step 8) {
                val chunk = world.chunks.getOrCreate(section.translate(map, Tile(x, z)))
                chunk.getEntities<StaticObject>(EntityType.STATIC_OBJECT)
                    .filter { obj -> obj.getDef().actions.orEmpty().any { it.equals("Climb-up", ignoreCase = true) } }
                    .forEach(world::remove)
            }
        }
    }
}
