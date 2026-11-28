package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getPositiveIntUnder
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.casting.mishaps.MishapBadEntity
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.TreeList
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.item.DyeColor
import net.minecraft.world.phys.Vec3

private fun List<Iota>.getFrame(env: CastingEnvironment, argc: Int): ItemFrame {
    val entity = getEntity(env.world, 0, argc)
    env.assertEntityInRange(entity)
    return entity as? ItemFrame ?: throw MishapBadEntity(entity, Component.translatable("ephemera.mishap.noitemframe"))
}

internal object OpReadFrameRotation : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment) =
        listOf(DoubleIota(args.getFrame(env, argc).rotation.toDouble()))
}

internal object OpSetFrameRotation : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val frame = args.getFrame(env, argc)
        val rotation = args.getPositiveIntUnder(1, ItemFrame.NUM_ROTATIONS, argc)
        val spell = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                frame.rotation = rotation
            }
        }
        return SpellAction.Result(spell, MediaConstants.DUST_UNIT / 10, emptyList())
    }
}

internal object OpNo : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getVec3(0, argc)
        env.assertVecInRange(pos)
        throw MishapNo(BlockPos.containing(pos))
    }

    private class MishapNo(private val pos: BlockPos) : Mishap() {
        override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.RED)
        override fun particleSpray(env: CastingEnvironment) = ParticleSpray.burst(Vec3.atCenterOf(pos), 1.0)
        override fun errorMessage(env: CastingEnvironment, errorCtx: Context) = error("ephemera:no")
        override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
    }
}
