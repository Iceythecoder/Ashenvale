package org.alter.plugins.content.combat

import dev.openrune.cache.tools.FeralFighterEffects
import org.alter.api.cfg.Animation
import org.alter.api.cfg.Graphic
import org.alter.api.ext.message
import org.alter.game.model.Tile
import org.alter.game.model.TileGraphic
import org.alter.game.model.attr.DIVINE_COVENANT_REDUCTION_ATTR
import org.alter.game.model.collision.rayCast
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Player
import org.alter.game.model.entity.Projectile
import org.alter.game.model.social.FriendsChat
import org.alter.game.model.timer.DIVINE_COVENANT_TIMER
import org.alter.game.model.timer.TimerKey
import org.alter.plugins.content.areas.draynor.DraynorSurvivalPlugin
import org.alter.rscm.RSCM.getRSCM
import kotlin.math.abs

internal enum class PriestAreaAbilities(val item: String, val config: String) {
    CONSECRATION("item.consecration", "consecration"),
    RADIANCE("item.divine_radiance", "radiance"),
    COVENANT("item.divine_covenant", "covenant");

    val cooldown = TimerKey("priest_${config}_cooldown")
    private val cooldownTicks = PriestAbilitySettings.number("$config.cooldown")
    private val damageRange = PriestAbilitySettings.range("$config.damage")
    private val healingRange = PriestAbilitySettings.range("$config.healing")

    fun activate(priest: Player) {
        if (!canCast(priest)) return
        if (this == CONSECRATION) {
            val range = PriestAbilitySettings.number("consecration.castRange", 1..15)
            GroundSpellTarget.select(priest, 4, range, { canCast(priest) }, radius()) { begin(priest, it) }
        } else {
            GroundSpellTarget.cancel(priest)
            begin(priest, priest.tile)
        }
    }

    private fun canCast(priest: Player): Boolean {
        if (!priest.isPriest || !priest.isAlive() || !priest.lock.canAttack() ||
            !priest.inventory.contains(getRSCM(item))
        ) return false
        if (!priest.timers.has(cooldown)) return true
        priest.message("That ability is still recharging.")
        return false
    }

    private fun begin(priest: Player, centre: Tile) {
        SigilCooldowns.start(priest, cooldown, cooldownTicks * priest.world.gameContext.cycleTime)
        priest.animate(Animation.TUMEKENS_SHADOW_ATTACK)
        priest.graphic(FeralFighterEffects.PRIEST)
        when (this) {
            CONSECRATION -> {
                priest.faceTile(centre)
                consecrate(priest, centre)
            }
            RADIANCE -> {
                pulse(priest, centre, radius(), manhattan = true)
                burstGraphic(priest, centre, radius(), manhattan = true)
            }
            COVENANT -> covenant(priest)
        }
    }

    private fun radius(): Int = PriestAbilitySettings.number("$config.radius", 1..8)

    private fun consecrate(priest: Player, centre: Tile) {
        val world = priest.world
        val duration = PriestAbilitySettings.number("consecration.duration")
        val interval = PriestAbilitySettings.number("consecration.interval", 1..duration)
        val radius = radius()
        world.queue {
            repeat(duration / interval) {
                wait(interval)
                if (!active(priest) || !MageAreaAbilities.sameInstance(priest, centre) ||
                    !priest.tile.isWithinRadius(centre, 16)) return@queue
                burstGraphic(priest, centre, radius, manhattan = false)
                pulse(priest, centre, radius, manhattan = false)
            }
        }
    }

    private fun covenant(priest: Player) {
        val world = priest.world
        val origin = priest.tile
        val instance = world.instanceAllocator.getMap(origin)
        val range = PriestAbilitySettings.number("covenant.healingRange", 1..15)
        val duration = PriestAbilitySettings.number("covenant.duration")
        val interval = PriestAbilitySettings.number("covenant.interval", 1..duration)
        val reduction = PriestAbilitySettings.number("covenant.reductionPercent", 0..100)
        val blastRadius = PriestAbilitySettings.number("covenant.explosionRadius", 1..8)
        val linked = allies(priest).filter { it.tile.isWithinRadius(origin, range) }
        for (ally in linked) {
            ally.timers[DIVINE_COVENANT_TIMER] = duration
            ally.attr[DIVINE_COVENANT_REDUCTION_ATTR] = reduction
            linkGraphic(priest, ally)
        }
        world.queue {
            for (tick in 1..duration) {
                wait(1)
                if (!active(priest) || world.instanceAllocator.getMap(priest.tile) !== instance) return@queue
                if (tick % interval != 0) continue
                val eligible = allies(priest)
                for (ally in linked) {
                    if (ally !in eligible || !ally.tile.isWithinRadius(priest.tile, range)) continue
                    linkGraphic(priest, ally)
                    heal(priest, ally)
                }
            }
            val centre = priest.tile
            burstGraphic(priest, centre, blastRadius, manhattan = false)
            hitEnemies(priest, centre, blastRadius, manhattan = false)
        }
    }

    private fun pulse(priest: Player, centre: Tile, radius: Int, manhattan: Boolean) {
        for (ally in allies(priest)) {
            if (inArea(centre, ally.tile, radius, manhattan)) heal(priest, ally)
        }
        hitEnemies(priest, centre, radius, manhattan)
    }

    private fun hitEnemies(priest: Player, centre: Tile, radius: Int, manhattan: Boolean) {
        val friendly = allies(priest)
        val enemies = MageAreaAbilities.foes(priest, centre, radius) { target ->
            when (target) {
                is Player -> target !in friendly
                is Npc -> isHostile(target, friendly)
                else -> false
            }
        }
        for (enemy in enemies) {
            if (manhattan && (0 until enemy.getSize()).none { x ->
                    (0 until enemy.getSize()).any { z -> inArea(centre, enemy.tile.transform(x, z), radius, true) }
                }) continue
            enemy.graphic(Graphic.HOLY_SANGUINESTI_HIT)
            MageAreaAbilities.damage(priest, enemy, priest.world.random(damageRange))
        }
    }

    private fun heal(priest: Player, ally: Player) {
        val missing = ally.getMaxHp() - ally.getCurrentHp()
        if (missing <= 0) return
        ally.setCurrentHp(ally.getCurrentHp() + minOf(missing, priest.world.random(healingRange)))
        ally.graphic(Graphic.HOLY_SANGUINESTI_HEAL, delay = 12)
    }

    companion object {
        private fun active(priest: Player): Boolean = priest.isPriest && priest.isOnline && priest.isAlive()

        private fun allies(priest: Player): Set<Player> =
            (DraynorSurvivalPlugin.healingParty(priest) ?: FriendsChat.members(priest).toList())
                .filterTo(linkedSetOf(priest)) {
                    it.isOnline && it.isAlive() && it.tile.height == priest.tile.height &&
                        MageAreaAbilities.sameInstance(priest, it.tile)
                }

        private fun isHostile(npc: Npc, allies: Set<Player>): Boolean =
            npc.attr[DraynorSurvivalPlugin.WAVE_ENEMY] == true || "vampyre" in npc.species ||
                npc.combatDef.aggressiveRadius > 0 || allies.any { it.getCombatTarget() === npc || npc.getCombatTarget() === it }

        fun inArea(centre: Tile, tile: Tile, radius: Int, manhattan: Boolean): Boolean {
            if (!centre.isWithinRadius(tile, radius)) return false
            return !manhattan || abs(centre.x - tile.x) + abs(centre.z - tile.z) <= radius
        }

        private fun burstGraphic(priest: Player, centre: Tile, radius: Int, manhattan: Boolean) {
            for (x in -radius..radius) for (z in -radius..radius) {
                val tile = centre.transform(x, z)
                if (!inArea(centre, tile, radius, manhattan) || !MageAreaAbilities.sameInstance(priest, tile)) continue
                if (tile != centre && !priest.world.lineValidator.rayCast(centre, tile, projectile = true)) continue
                val delay = if (manhattan) (abs(x) + abs(z)) * 4 else 0
                priest.world.spawn(TileGraphic(tile, Graphic.HOLY_SANGUINESTI_HIT, 0, delay))
            }
        }

        private fun linkGraphic(priest: Player, ally: Player) {
            if (ally === priest) return
            priest.world.spawn(Projectile.Builder().setStart(priest.tile).setTarget(ally)
                .setGfx(Graphic.HOLY_SANGUINESTI_PROJECTILE).setStartHeight(35).setEndHeight(35).build())
        }
    }
}
