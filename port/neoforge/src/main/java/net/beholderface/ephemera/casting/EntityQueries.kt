package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapBadLocation
import at.petrak.hexcasting.api.casting.mishaps.MishapImmuneEntity
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import ram.talia.hexal.common.entities.BaseCastingWisp
import ram.talia.hexal.common.entities.BaseWisp
import ram.talia.hexal.common.entities.WanderingWisp

object OpGetRider : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val mount = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(mount)
        return listOf(ListIota(mount.passengers.map(::EntityIota)))
    }
}

object OpGetMount : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val rider = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(rider)
        return listOf(rider.vehicle?.let(::EntityIota) ?: NullIota())
    }
}

object OpRideWisp : SpellAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val caster = env.castingEntity ?: throw MishapBadCaster()
        val wisp = args.getEntity(env.world, 0, argc) as? BaseWisp
            ?: throw MishapInvalidIota.ofType(args[0], 0, "wisp")
        env.assertEntityInRange(wisp)
        val rangeSquared = if (wisp is BaseCastingWisp) wisp.maxSqrCastingDistance() else 16.0
        if (wisp.distanceToSqr(caster) > rangeSquared) throw MishapBadLocation(caster.position())
        if (wisp.owner() != caster.uuid && wisp !is WanderingWisp) throw MishapImmuneEntity(wisp)
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                caster.startRiding(wisp)
            }
        }, MediaConstants.SHARD_UNIT, emptyList())
    }
}

object OpDismount : SpellAction {
    override val argc = 0
    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val caster = env.castingEntity ?: throw MishapBadCaster()
        return SpellAction.Result(object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                caster.stopRiding()
            }
        }, MediaConstants.DUST_UNIT / 100, emptyList())
    }
}
