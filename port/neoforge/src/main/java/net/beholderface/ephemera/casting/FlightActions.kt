package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPlayer
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.forge.casting.CastingPlayerData
import net.minecraft.server.level.ServerPlayer
import kotlin.math.hypot

internal class OpFlightQuery(private val remaining: Boolean) : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val target = args.getPlayer(env.world, 0, argc)
        val flight = CastingPlayerData.getFlight(target) ?: return listOf(NullIota())
        // Older Ephemera clears flight through this sentinel.
        if (flight.timeLeft == 0 && flight.radius == 0.0) return listOf(NullIota())
        if (!remaining) return listOf(BooleanIota(flight.radius != -1.0))
        if (flight.timeLeft != -1) return listOf(DoubleIota(flight.timeLeft / 20.0))

        val origin = flight.origin()
        val horizontalDistance = hypot(target.x - origin.x, target.z - origin.z)
        return listOf(DoubleIota(flight.radius - horizontalDistance))
    }
}

internal object OpCancelFlight : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val spell = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                val caster = env.castingEntity as? ServerPlayer ?: return
                if (CastingPlayerData.getFlight(caster) == null) return

                CastingPlayerData.setFlight(caster, null)
                if (!caster.isCreative && !caster.isSpectator) {
                    caster.abilities.flying = false
                    caster.abilities.mayfly = false
                    caster.onUpdateAbilities()
                }
            }
        }
        return SpellAction.Result(spell, MediaConstants.DUST_UNIT / 10, emptyList())
    }
}
