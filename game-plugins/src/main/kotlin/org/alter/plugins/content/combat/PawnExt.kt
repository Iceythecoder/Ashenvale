package org.alter.plugins.content.combat

import dev.openrune.cache.filestore.definition.data.ParamMapper
import org.alter.api.EquipmentType
import org.alter.api.HitType
import org.alter.api.ProjectileType
import org.alter.api.ext.hit
import org.alter.api.ext.hasEquipped
import org.alter.game.model.Tile
import org.alter.game.model.attr.COMBAT_TARGET_FOCUS_ATTR
import org.alter.game.model.combat.CombatClass
import org.alter.game.model.combat.PawnHit
import org.alter.game.model.entity.Pawn
import org.alter.game.model.entity.Npc
import org.alter.game.model.entity.Player
import org.alter.game.model.entity.Projectile
import org.alter.game.model.queue.QueueTask
import org.alter.game.model.timer.ACTIVE_COMBAT_TIMER
import org.alter.plugins.content.combat.formula.CombatFormula
import org.alter.plugins.content.combat.strategy.MeleeCombatStrategy
import java.lang.ref.WeakReference

internal fun vampyreArmourBonus(attacker: Pawn, target: Pawn): Int {
    if (attacker !is Player || target !is Npc) return 0
    val definition = target.def
    val name = definition.name.orEmpty().lowercase()
    val vampyre = definition.params?.get(ParamMapper.npc.PRIMARY_SLAYER_CATEGORY) ==
        ParamMapper.npc.SLAYER_CATEGORIES.VAMPYRES ||
        "vampyre" in target.species || "vampyre" in name || "vampire" in name ||
        MeleeCombatStrategy.isVampyreBoss(target)
    if (!vampyre) return 0

    var bonus = 0
    if (attacker.hasEquipped(EquipmentType.HEAD, "item.full_helm_of_the_dark")) bonus += 250
    if (attacker.hasEquipped(EquipmentType.CHEST, "item.protection_of_the_dark")) bonus += 250
    if (attacker.hasEquipped(EquipmentType.LEGS, "item.greaves_of_the_dark")) bonus += 250
    return bonus
}

/**
 * @author Tom <rspsmods@gmail.com>
 */

fun Pawn.isAttacking(): Boolean = attr[COMBAT_TARGET_FOCUS_ATTR]?.get() != null

fun Pawn.isBeingAttacked(): Boolean = timers.has(ACTIVE_COMBAT_TIMER)

fun Pawn.getCombatTarget(): Pawn? = attr[COMBAT_TARGET_FOCUS_ATTR]?.get()

fun Pawn.setCombatTarget(target: Pawn) = target.also { attr[COMBAT_TARGET_FOCUS_ATTR] = it as WeakReference<Pawn> }

fun Pawn.removeCombatTarget() = attr.remove(COMBAT_TARGET_FOCUS_ATTR)

fun Pawn.canEngageCombat(target: Pawn): Boolean = Combat.canEngage(this, target)

fun Pawn.canAttack(
    target: Pawn,
    combatClass: CombatClass,
): Boolean = Combat.canAttack(this, target, combatClass)

fun Pawn.isAttackDelayReady(): Boolean = Combat.isAttackDelayReady(this)

fun Pawn.combatRaycast(
    target: Pawn,
    distance: Int,
    projectile: Boolean,
): Boolean = Combat.raycast(this, target, distance, projectile)

suspend fun Pawn.canAttackMelee(
    it: QueueTask,
    target: Pawn,
    moveIfNeeded: Boolean,
): Boolean =
    Combat.areBordering(tile.x, tile.z, getSize(), getSize(), target.tile.x, target.tile.z, target.getSize(), target.getSize()) ||
        moveIfNeeded && moveToAttackRange(it, target, distance = 0, projectile = false)

fun Pawn.dealHit(
    target: Pawn,
    formula: CombatFormula,
    delay: Int,
    onHit: (PawnHit) -> Unit = {},
): PawnHit {
    val accuracy = formula.getAccuracy(this, target)
    val maxHit = formula.getMaxHit(this, target)
    val landHit = accuracy >= world.randomDouble()
    return dealHit(target, maxHit, landHit, delay, onHit = onHit)
}

fun Pawn.dealHit(
    target: Pawn,
    maxHit: Int,
    landHit: Boolean,
    delay: Int,
    damageBonusPercent: Int = 0,
    minHit: Int = 0,
    transformDamage: (Int) -> Int = { it },
    onHit: (PawnHit) -> Unit = {},
): PawnHit {
    val hit =
        if (landHit) {
            val baseHit = world.random(minHit..maxHit)
            // Randomly round fractional damage so small hits get the full bonus on average.
            val bonus = baseHit * (damageBonusPercent * 100 + vampyreArmourBonus(this, target))
            val roundedBonus = bonus / 10_000 +
                if (bonus % 10_000 > 0 && world.random(9_999) < bonus % 10_000) 1 else 0
            val hit = transformDamage(baseHit + roundedBonus)
            if (baseHit == maxHit && this@dealHit is Player) {
                target.hit(damage = hit, type = HitType.HIT_MAX, delay = delay, attackersIndex = this.index) // maxhit type
            } else {
                target.hit(damage = hit, delay = delay, attackersIndex = this.index)
            }
        } else {
            target.hit(damage = 0, type = HitType.BLOCK, delay = delay, attackersIndex = this.index)
        }

    val pawnHit = PawnHit(hit, landHit)

    hit.setCancelIf { isDead() }
    hit.addAction { onHit(pawnHit) }
    hit.addAction {
        val pawn = this@dealHit
        Combat.postDamage(pawn, target)
    }
    if (landHit) {
        hit.addAction {
            val pawn = this@dealHit
            target.damageMap.add(pawn, hit.hitmarks.sumOf { it.damage })
        }
    }
    return pawnHit
}

suspend fun Pawn.moveToAttackRange(
    it: QueueTask,
    target: Pawn,
    distance: Int,
    projectile: Boolean,
): Boolean = Combat.moveToAttackRange(it, this, target, distance, projectile)

fun Pawn.postAttackLogic(target: Pawn) = Combat.postAttack(this, target)

fun Pawn.createProjectile(
    target: Tile,
    gfx: Int,
    type: ProjectileType,
    endHeight: Int = -1,
): Projectile {
    val builder =
        Projectile.Builder()
            .setTiles(start = tile, target = target)
            .setGfx(gfx = gfx)
            .setHeights(startHeight = type.startHeight, endHeight = if (endHeight != -1) endHeight else type.endHeight)
            .setSlope(angle = type.angle, steepness = type.steepness)
            .setTimes(delay = type.delay, lifespan = type.delay + Combat.getProjectileLifespan(this, target, type))

    return builder.build()
}

fun Pawn.createProjectile(
    target: Pawn,
    gfx: Int,
    type: ProjectileType,
    endHeight: Int = -1,
): Projectile {
    val builder =
        Projectile.Builder()
            .setTiles(start = tile, target = target)
            .setGfx(gfx = gfx)
            .setHeights(startHeight = type.startHeight, endHeight = if (endHeight != -1) endHeight else type.endHeight)
            .setSlope(angle = type.angle, steepness = type.steepness)
            .setTimes(delay = type.delay, lifespan = type.delay + Combat.getProjectileLifespan(this, target.tile, type))

    return builder.build()
}
