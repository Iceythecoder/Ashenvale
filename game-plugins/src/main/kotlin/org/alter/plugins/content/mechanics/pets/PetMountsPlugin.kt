package org.alter.plugins.content.mechanics.pets

import dev.openrune.cache.tools.PetMountScripts
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import org.alter.api.ext.message
import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.info.NpcInfo
import org.alter.game.model.Tile
import org.alter.game.model.World
import org.alter.game.model.attr.COMMAND_ARGS_ATTR
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.move.moveTo
import org.alter.game.model.move.walkTo
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.game.model.timer.ATTACK_DELAY
import org.alter.game.model.timer.TimerKey
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.rscm.RSCM.getRSCM
import kotlin.math.abs

class PetMountsPlugin(repository: PluginRepository, world: World, server: Server) :
    KotlinPlugin(repository, world, server) {
    private data class Pet(val item: Int, val npc: Int)
    private data class ActivePet(
        val pet: Pet,
        var lastOwnerTile: Tile,
        var follower: Npc?,
        var mounted: Boolean = false,
        var teleportCount: Long = 0,
    )

    private val active = mutableMapOf<Player, ActivePet>()
    private val cycle = TimerKey()
    private val pets = listOf(
        "pet_rock" to "pet_rock_5983",
        "hellpuppy" to "hellpuppy_3099",
        "bloodhound" to "bloodhound_7232",
        "vorki" to "vorki_8029",
        "prince_black_dragon" to "prince_black_dragon_6636",
        "baby_mole" to "baby_mole_6635",
        "pet_kraken" to "kraken_6640",
        "chompy_chick" to "chompy_chick_4002",
        "venenatis_spiderling" to "venenatis_spiderling_5557",
        "callisto_cub" to "callisto_cub_5558",
        "scorpias_offspring" to "scorpias_offspring_5561",
        "heron" to "heron_6722",
        "rock_golem" to "rock_golem_7451",
        "beaver" to "beaver_12181",
        "giant_squirrel" to "giant_squirrel_7351",
        "tangleroot" to "tangleroot_7352",
        "rocky" to "rocky_7353",
        "phoenix" to "phoenix_3081",
        "olmlet" to "olmlet_7520",
        "skotos" to "skotos_7671",
        "lil_zik" to "lil_zik_8337",
    ).map { (item, npc) -> Pet(getRSCM("item.$item"), getRSCM("npc.$npc")) }

    init {
        onLogin { sync(player) }
        onLogout { dismiss(player) }
        onPlayerPreDeath { dismiss(player) }
        onTimer(cycle) {
            update(player)
            if (player in active) player.timers[cycle] = 1
        }
        onCommand("petmountsync") { sync(player) }
        onCommand("dismount") { dismount(player) }
        onCommand("dismisspet") { dismiss(player) }
        onCommand("ride") { ride(player, player.attr[COMMAND_ARGS_ATTR]?.firstOrNull()?.toIntOrNull()) }
        onCommand("mount") { ride(player, player.attr[COMMAND_ARGS_ATTR]?.firstOrNull()?.toIntOrNull()) }
        onCommand("callpet") {
            val requested = player.attr[COMMAND_ARGS_ATTR]?.firstOrNull()?.toIntOrNull()
            val pet = ownedPet(player, requested)
            if (pet == null) player.message("You need a supported pet item in your inventory.")
            else call(player, pet)
        }
    }

    private fun ownedPet(player: Player, requested: Int?): Pet? =
        pets.firstOrNull { (requested == null || it.npc == requested) && player.inventory.contains(it.item) }

    private fun permitted(player: Player): Boolean =
        player.isAlive() && player.lock.canMove() && player.tile.z < 3520 &&
            world.instanceAllocator.getMap(player.tile) == null &&
            !player.timers.has(ACTIVE_COMBAT_TIMER) && !player.timers.has(ATTACK_DELAY)

    private fun call(player: Player, pet: Pet): ActivePet? {
        if (!permitted(player)) return null
        val current = active[player]
        if (current?.pet == pet) return current
        dismiss(player)
        val follower = spawnFollower(player, pet) ?: return null
        return ActivePet(pet, player.tile, follower).also {
            active[player] = it
            player.timers[cycle] = 1
            send(player, player.index, 0, follower.index)
        }
    }

    private fun spawnFollower(player: Player, pet: Pet): Npc? {
        val follower = Npc(pet.npc, player.tile, world)
        if (!world.spawn(follower)) return null
        follower.respawns = false
        follower.attackableOverride = false
        NpcInfo(follower).setAllOpsInvisible()
        return follower
    }

    private fun ride(player: Player, requested: Int?) {
        if (!permitted(player)) {
            player.message("You can't mount here or while in combat.")
            return
        }
        val preferred = requested ?: active[player]?.pet?.npc
        val pet = ownedPet(player, preferred)
        if (pet == null) {
            player.message("You need the corresponding pet item in your inventory to ride it.")
            return
        }
        val state = call(player, pet) ?: return
        if (state.mounted) return
        state.follower?.let(world::remove)
        state.follower = null
        state.mounted = true
        player.ridingPet = true
        state.lastOwnerTile = player.tile
        state.teleportCount = player.teleportCount
        broadcast(player, pet.npc)
    }

    private fun dismount(player: Player) {
        val state = active[player] ?: return
        if (!state.mounted) return
        if (!player.inventory.contains(state.pet.item) || !player.isAlive()) {
            dismiss(player)
            return
        }
        state.mounted = false
        player.ridingPet = false
        state.follower = spawnFollower(player, state.pet)
        broadcast(player, 0)
    }

    private fun dismiss(player: Player) {
        player.ridingPet = false
        val state = active.remove(player) ?: return
        state.follower?.let(world::remove)
        broadcast(player, 0)
    }

    private fun update(player: Player) {
        val state = active[player] ?: return
        if (!player.inventory.contains(state.pet.item) || !player.isAlive() ||
            world.instanceAllocator.getMap(player.tile) != null || player.tile.z >= 3520
        ) {
            dismiss(player)
            return
        }
        val previous = state.lastOwnerTile
        state.lastOwnerTile = player.tile
        if (state.mounted && (!permitted(player) || state.teleportCount != player.teleportCount ||
                previous.height != player.tile.height ||
                abs(previous.x - player.tile.x) > 4 || abs(previous.z - player.tile.z) > 4)
        ) {
            dismount(player)
        }
        val follower = state.follower ?: return
        if (follower.tile.height != player.tile.height || follower.tile.getDistance(player.tile) > 8) {
            follower.moveTo(player.tile)
        } else if (follower.tile.getDistance(player.tile) > 2 && previous != player.tile) {
            follower.walkTo(previous)
        }
    }

    private fun sync(viewer: Player) {
        send(viewer, viewer.index, active[viewer]?.takeIf { it.mounted }?.pet?.npc ?: 0, active[viewer]?.follower?.index ?: -1)
        for ((owner, state) in active) {
            if (owner !== viewer && state.mounted) send(viewer, owner.index, state.pet.npc, -1)
        }
    }

    private fun broadcast(owner: Player, model: Int) {
        world.players.forEach { viewer ->
            send(viewer, owner.index, model, if (viewer === owner) active[owner]?.follower?.index ?: -1 else -1)
        }
    }

    private fun send(viewer: Player, owner: Int, model: Int, follower: Int) {
        viewer.write(RunClientScript(PetMountScripts.UPDATE, listOf(owner, model, follower)))
    }
}
