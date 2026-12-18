package org.alter.plugins.content.areas.draynor

import org.alter.api.ext.openDoor
import org.alter.game.model.Area
import org.alter.game.model.EntityType
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.entity.StaticObject
import org.alter.game.model.instance.InstancedChunkSet
import org.alter.game.model.instance.InstancedMap
import org.alter.plugins.content.objects.door.DoorService
import org.rsmod.routefinder.flag.CollisionFlag

internal object DraynorSurvivalArena {
    val exit = Tile(3108, 3350)
    val entry = Tile(3109, 3359)
    val spectator = Tile(3111, 3373)
    private val source = Area(3088, 3344, 3127, 3375)
    private val playable = Area(3092, 3346, 3125, 3371)
    private const val PADDING = 8

    data class Approach(val name: String, val spawn: Tile)

    val approaches = listOf(
        Approach("southwest grounds", Tile(3103, 3351)),
        Approach("front path", Tile(3108, 3347)),
        Approach("southeast grounds", Tile(3114, 3348)),
    )
    val frontHall = Tile(3108, 3355)

    val chunks = InstancedChunkSet.Builder().apply {
        for (x in source.bottomLeftX..source.topRightX step 8) {
            for (z in source.bottomLeftY..source.topRightY step 8) {
                set((x - source.bottomLeftX + PADDING) / 8, (z - source.bottomLeftY + PADDING) / 8, copy = Tile(x, z))
            }
        }
    }.build()

    fun translate(map: InstancedMap, tile: Tile): Tile =
        map.area.bottomLeft.transform(tile.x - source.bottomLeftX + PADDING, tile.z - source.bottomLeftY + PADDING)

    fun combatTile(map: InstancedMap, tile: Tile): Boolean {
        val origin = translate(map, playable.bottomLeft)
        return tile.height == 0 && tile.x in origin.x..origin.x + playable.topRightX - playable.bottomLeftX &&
            tile.z in origin.z..origin.z + playable.topRightY - playable.bottomLeftY
    }

    fun prepare(world: World, map: InstancedMap) {
        val doors = world.getService(DoorService::class.java)
        for (x in source.bottomLeftX..source.topRightX step 8) {
            for (z in source.bottomLeftY..source.topRightY step 8) {
                val chunk = world.chunks.getOrCreate(translate(map, Tile(x, z)))
                chunk.getEntities<StaticObject>(EntityType.STATIC_OBJECT).toList().forEach { obj ->
                    val def = obj.getDef()
                    val actions = def.actions.orEmpty()
                    val access = actions.any { it?.startsWith("Climb", ignoreCase = true) == true } ||
                        def.name in setOf("Staircase", "Ladder", "Trapdoor")
                    if (access) {
                        world.remove(obj)
                    } else if (obj.type in 0..3 && def.name?.contains("door", ignoreCase = true) == true &&
                        actions.any { it.equals("Open", ignoreCase = true) }) {
                        val pair = doors?.doubleDoors?.firstOrNull { it.closed.left == obj.id || it.closed.right == obj.id }
                        val leftLeaf = pair?.closed?.left == obj.id || obj.id == 134
                        val opened = if (pair != null) {
                            if (leftLeaf) pair.opened.left else pair.opened.right
                        } else {
                            doors?.doors?.firstOrNull { it.closed == obj.id }?.opened ?: obj.id
                        }
                        world.openDoor(obj, opened, invertRot = leftLeaf)
                    }
                }
            }
        }
        for (x in source.bottomLeftX..source.topRightX) {
            for (z in source.bottomLeftY..source.topRightY) {
                val tile = translate(map, Tile(x, z))
                if (!playable.contains(x, z)) {
                    world.collision.add(tile.x, tile.z, tile.height, CollisionFlag.BLOCK_WALK)
                }
            }
        }
    }
}
