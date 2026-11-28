package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPositiveInt
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import ram.talia.hexal.api.linkable.ILinkable
import ram.talia.hexal.api.linkable.LinkableRegistry

object OpNetworkScan : ConstMediaAction {
    override val argc = 2
    override val mediaCost = MediaConstants.DUST_UNIT / 8

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val start = LinkableRegistry.linkableFromIota(args[0], env.world)
            ?: throw MishapInvalidIota.ofType(args[0], 1, "linkable")
        env.assertVecInRange(start.getPosition())
        val depth = args.getPositiveInt(1, argc).coerceAtMost(32)
        return listOf(ListIota(connectedNodes(start, depth).map { it.asActionResult.first() }))
    }
}

internal fun connectedNodes(start: ILinkable, depth: Int): List<ILinkable> =
    LinkTraversal.connected(start, depth, ILinkable::reference) { node ->
        (0 until node.numLinked()).asSequence().mapNotNull(node::getLinked).filter(node::isInRange)
    }
