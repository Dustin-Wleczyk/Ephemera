package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.pigment.FrozenPigment
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.common.blocks.BlockConjured
import at.petrak.hexcasting.common.blocks.entity.BlockEntityConjured
import net.minecraft.core.BlockPos
import net.minecraft.util.Util
import net.minecraft.resources.Identifier
import net.neoforged.neoforge.capabilities.BlockCapability
import java.util.function.Consumer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import ram.talia.moreiotas.api.casting.iota.ItemTypeIota

internal object OpPaintConjured : SpellAction {
    override val argc = 2
    private val lanternPigment = BlockCapability.createVoid(
        Identifier.fromNamespaceAndPath("oneironaut", "wisp_lantern_pigment"), FrozenPigment::class.java)
    private val lanternPaint = BlockCapability.createVoid(
        Identifier.fromNamespaceAndPath("oneironaut", "wisp_lantern_paint"), Consumer::class.java)

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val target = args.getVec3(0, argc)
        env.assertVecInRange(target)
        val pos = BlockPos.containing(target)
        val conjured = env.world.getBlockEntity(pos) as? BlockEntityConjured
        if (conjured == null && env.world.getCapability(lanternPaint, pos) == null) throw MishapNonconjured(pos)
        val current = conjured?.colorizer ?: env.world.getCapability(lanternPigment, pos)
        val caster = env.castingEntity?.uuid
        val owner = caster ?: Util.NIL_UUID
        val stack = (args[1] as? ItemTypeIota)?.item?.defaultInstance
        val pigment = if (stack != null && HexAPI.instance().findPigment(stack, owner) != null) {
            FrozenPigment(stack, owner)
        } else {
            env.pigment
        }
        val cost = if (current != null && caster == current.owner()) MediaConstants.DUST_UNIT / 10 else MediaConstants.DUST_UNIT
        return SpellAction.Result(Paint(pos, pigment), cost, listOf(ParticleSpray.cloud(target, 2.0)))
    }

    private data class Paint(val pos: BlockPos, val pigment: FrozenPigment) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            if (!env.canEditBlockAt(pos)) return
            if (env.world.getBlockEntity(pos) is BlockEntityConjured) {
                BlockConjured.setColor(env.world, pos, pigment)
            } else {
                @Suppress("UNCHECKED_CAST")
                val paint = env.world.getCapability(lanternPaint, pos) as? Consumer<FrozenPigment>
                paint?.accept(pigment)
            }
        }
    }

    private class MishapNonconjured(private val pos: BlockPos) : Mishap() {
        override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.PURPLE)
        override fun particleSpray(env: CastingEnvironment) = ParticleSpray.burst(Vec3.atCenterOf(pos), 1.0)
        override fun errorMessage(env: CastingEnvironment, errorCtx: Context) =
            error("ephemera:nonconjured", pos.toShortString(), blockAtPos(env, pos))

        override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>): TreeList<Iota> {
            val center = Vec3.atCenterOf(pos)
            env.world.explode(null, center.x, center.y, center.z, 0.25f, Level.ExplosionInteraction.NONE)
            return stack
        }
    }
}
