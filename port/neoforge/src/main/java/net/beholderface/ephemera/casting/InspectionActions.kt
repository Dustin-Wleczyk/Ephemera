package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.OperationResult
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.SpellContinuation
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.common.lib.hex.HexEvalSounds
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.LivingEntity

internal object OpGaussianRandom : ConstMediaAction {
    override val argc = 0
    override fun execute(args: List<Iota>, env: CastingEnvironment) = listOf(DoubleIota(env.world.random.nextGaussian()))
}

internal object OpIotaSize : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment) = listOf(DoubleIota(args[0].size().toDouble()))
}

internal object OpStackSizeDeep : Action {
    override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
        val size = image.stack.sumOf { it.size().toLong() }
        val updated = image.withUsedOp().copy(stack = image.stack.appended(DoubleIota(size.toDouble())))
        return OperationResult(updated, emptyList(), continuation, HexEvalSounds.NORMAL_EXECUTE.get())
    }
}

internal class OpHandDurability(private val other: Boolean) : ConstMediaAction {
    override val argc = 0
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val caster = env.castingEntity as? LivingEntity ?: throw MishapBadCaster()
        val stack = caster.getItemInHand(if (other) env.otherHand else env.castingHand)
        return listOf(if (stack.isDamageableItem) DoubleIota((stack.maxDamage - stack.damageValue).toDouble()) else NullIota())
    }
}

internal object OpCollisionProbe : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val point = args.getVec3(0, argc)
        val pos = BlockPos.containing(point)
        val local = point.subtract(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
        val state = env.world.getBlockState(pos)
        val intersects = sequenceOf(state.getShape(env.world, pos), state.getCollisionShape(env.world, pos))
            .flatMap { it.toAabbs().asSequence() }
            .any { local.x >= it.minX && local.x <= it.maxX &&
                local.y >= it.minY && local.y <= it.maxY && local.z >= it.minZ && local.z <= it.maxZ }
        return listOf(BooleanIota(intersects))
    }
}
