package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPositiveDoubleUnderInclusive
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.misc.MediaConstants
import net.beholderface.ephemera.networking.ParticleBurstPayload

internal object OpParticleBurst : SpellAction {
    override val argc = 4

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val origin = args.getVec3(0, argc)
        env.assertVecInRange(origin)
        val velocity = args.getVec3(1, argc)
        val direction = if (velocity.lengthSqr() > 4.0) velocity.normalize().scale(2.0) else velocity
        val positionSpread = args.getPositiveDoubleUnderInclusive(2, 4.0, argc)
        val speedSpread = args.getPositiveDoubleUnderInclusive(3, 4.0, argc)
        val payload = ParticleBurstPayload(origin, direction, positionSpread, speedSpread, env.pigment)
        val spell = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                HexAPI.instance().sendPacketNear(env.world, origin, 128.0, payload)
            }
        }
        return SpellAction.Result(spell, MediaConstants.DUST_UNIT / 100, emptyList())
    }
}
