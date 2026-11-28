package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import net.minecraft.core.Direction
import net.minecraft.world.phys.Vec3
import ram.talia.moreiotas.api.casting.iota.StringIota
import java.util.Locale

object OpGetPropertyValue : ConstMediaAction {
    override val argc = 2
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val position = args.getBlockPos(0, argc)
        env.assertVecInRange(args.getVec3(0, argc))
        val key = (args[1] as? StringIota)?.string?.lowercase(Locale.ROOT)
            ?: throw MishapInvalidIota.ofType(args[1], 0, "string")
        val state = env.world.getBlockState(position)
        val value = state.properties.firstOrNull { it.name == key }?.let { state.getValue(it) }
        return listOf(when (value) {
            null -> NullIota()
            is Boolean -> BooleanIota(value)
            is Int -> DoubleIota(value.toDouble())
            is Direction -> Vec3Iota(Vec3.atLowerCornerOf(value.unitVec3i))
            is Enum<*> -> StringIota.make(value.name)
            else -> StringIota.make(value.toString())
        })
    }
}
