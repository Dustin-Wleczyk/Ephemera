package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getLivingEntityButNotArmorStand
import at.petrak.hexcasting.api.casting.getPositiveDouble
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import net.beholderface.ephemera.casting.iotatypes.PotionIota
import net.minecraft.core.Holder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.DyeColor
import net.minecraft.world.phys.AABB
import kotlin.math.floor
import kotlin.math.pow

private fun List<Iota>.getEffect(index: Int, argc: Int, allowShroud: Boolean = true): Holder<MobEffect> {
    val iota = this[index]
    val effect = (iota as? PotionIota)?.effect ?: throw MishapInvalidIota.ofType(iota, argc - index - 1, "ephemera:status")
    if (!allowShroud && effect == detectionResistance()) throw MishapInvalidIota.ofType(iota, argc - index - 1, "ephemera:visiblestatus")
    return effect
}

private fun detectionResistance() = BuiltInRegistries.MOB_EFFECT.get(Identifier.parse("oneironaut:detection_resistance")).orElse(null)

private class MissingEffectMishap(val target: LivingEntity, val effect: Holder<MobEffect>) : Mishap() {
    override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.BLUE)
    override fun particleSpray(env: CastingEnvironment) = ParticleSpray.burst(target.position(), 1.0)
    override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
        error("ephemera:missingeffect", target.name, effect.value().displayName)
    override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>): TreeList<Iota> {
        target.addEffect(MobEffectInstance(MobEffects.NAUSEA, 30 * 20))
        return stack
    }
}

object OpGetEffects : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val target = args.getLivingEntityButNotArmorStand(env.world, 0, argc)
        val effects = target.activeEffects.mapTo(mutableListOf<Iota>()) { PotionIota(it.effect) }
        if (!target.hasEffect(MobEffects.ABSORPTION) && target.absorptionAmount > 0) effects.add(PotionIota(MobEffects.ABSORPTION))
        return listOf(ListIota(effects))
    }
}

object OpGetEffectCategory : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment) = listOf(DoubleIota(
        when (args.getEffect(0, argc).value().category) {
            MobEffectCategory.BENEFICIAL -> 1.0
            MobEffectCategory.HARMFUL -> -1.0
            else -> 0.0
        }))
}

object OpGetAbsorption : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment) =
        listOf(DoubleIota(args.getLivingEntityButNotArmorStand(env.world, 0, argc).absorptionAmount.toDouble()))
}

class OpGetStatusDetail(private val strength: Boolean) : ConstMediaAction {
    override val argc = 2
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val target = args.getLivingEntityButNotArmorStand(env.world, 0, argc)
        val effect = args.getEffect(1, argc)
        val existing = target.getEffect(effect)
        val value = if (existing != null) {
            if (strength) (existing.amplifier + 1).toDouble() else existing.duration / 20.0
        } else if (effect == MobEffects.ABSORPTION && target.absorptionAmount > 0) {
            if (strength) floor(target.absorptionAmount / 4.0) else -1.0
        } else throw MissingEffectMishap(target, effect)
        return listOf(DoubleIota(value))
    }
}

class OpGetEntitiesByStatus(private val invert: Boolean, private val single: Boolean = false) : ConstMediaAction {
    override val argc = if (single) 2 else 3

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val effect = args.getEffect(0, argc, allowShroud = single)
        val target = args.getVec3(1, argc)
        env.assertVecInRange(target)
        val radius = if (single) 0.5 else args.getPositiveDouble(2, argc)
        val resistance = detectionResistance()
        val entities = env.world.getEntitiesOfClass(LivingEntity::class.java,
            AABB.ofSize(target, 2 * radius, 2 * radius, 2 * radius)) {
            env.isEntityInRange(it) && (resistance == null || !it.hasEffect(resistance)) &&
                (it.hasEffect(effect) || (effect == MobEffects.ABSORPTION && it.absorptionAmount > 0)) != invert &&
                (single || it.distanceToSqr(target) <= radius * radius)
        }.sortedBy { it.distanceToSqr(target) }
        return if (single) listOf(entities.firstOrNull()?.let(::EntityIota) ?: NullIota()) else listOf(ListIota(entities.map(::EntityIota)))
    }
}

object OpRemoveStatus : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val target = args.getLivingEntityButNotArmorStand(env.world, 0, argc)
        val effect = args.getEffect(1, argc)
        val existing = target.getEffect(effect)
            ?: if (effect == MobEffects.ABSORPTION && target.absorptionAmount > 0) {
                MobEffectInstance(MobEffects.ABSORPTION, 60, floor(target.absorptionAmount / 4.0).toInt())
            } else throw MissingEffectMishap(target, effect)
        val exponent = when (effect.value().category) {
            MobEffectCategory.BENEFICIAL -> 1.1
            MobEffectCategory.NEUTRAL -> 1.5
            MobEffectCategory.HARMFUL -> 2.0
            else -> if (target == env.castingEntity) 1.0 else 2.0
        }
        var cost = if (existing.isInfiniteDuration) 0L else
            ((existing.amplifier + 1.0).coerceAtMost(5.0).pow(exponent) *
                (existing.duration / 20.0).coerceAtMost(20.0 * 60 * 10) * MediaConstants.DUST_UNIT).toLong()
        if (exponent == 1.1) cost /= 10
        return SpellAction.Result(RemoveEffect(target, effect, existing.isInfiniteDuration), cost,
            listOf(ParticleSpray.cloud(env.mishapSprayPos(), 2.0)))
    }

    private data class RemoveEffect(val target: LivingEntity, val effect: Holder<MobEffect>, val infinite: Boolean) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            if (infinite) return
            target.removeEffect(effect)
            if (effect == MobEffects.ABSORPTION) target.absorptionAmount = 0f
        }
    }
}
