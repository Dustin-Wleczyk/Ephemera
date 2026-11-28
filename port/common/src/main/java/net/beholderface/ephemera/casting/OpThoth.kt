package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.eval.OperationResult
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage
import at.petrak.hexcasting.api.casting.eval.vm.ContinuationFrame
import at.petrak.hexcasting.api.casting.eval.vm.FrameForEach
import at.petrak.hexcasting.api.casting.eval.vm.SpellContinuation
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.Mishap
import at.petrak.hexcasting.api.utils.TreeList
import at.petrak.hexcasting.api.casting.CastingRegistries
import net.minecraft.world.item.DyeColor

internal class OpThoth(private val pop: Boolean) : Action {
    override fun operate(env: CastingEnvironment, image: CastingImage, continuation: SpellContinuation): OperationResult {
        val intervening = ArrayList<ContinuationFrame>()
        var cursor = continuation
        while (cursor is SpellContinuation.NotDone && cursor.frame !is FrameForEach) {
            if (pop) intervening.add(cursor.frame)
            cursor = cursor.next
        }
        val frame = (cursor as? SpellContinuation.NotDone)?.frame as? FrameForEach
        var next = continuation
        val output = if (!pop) {
            DoubleIota((frame?.acc?.size ?: -1).toDouble())
        } else {
            if (frame == null) throw MishapNoThoth()
            if (frame.acc.isEmpty()) {
                NullIota()
            } else {
                val updated = (cursor as SpellContinuation.NotDone).copy(frame = frame.copy(acc = frame.acc.dropRight(1)))
                next = intervening.asReversed().fold<ContinuationFrame, SpellContinuation>(updated) { tail, before ->
                    tail.pushFrame(before)
                }
                frame.acc.last()
            }
        }
        return OperationResult(image.withUsedOp().copy(stack = image.stack.appended(output)), emptyList(),
            next, CastingRegistries.active().sound("operator"))
    }

    private class MishapNoThoth : Mishap() {
        override fun accentColor(env: CastingEnvironment, errorCtx: Context) = dyeColor(DyeColor.CYAN)
        override fun execute(env: CastingEnvironment, errorCtx: Context, stack: TreeList<Iota>) = stack
        override fun errorMessage(env: CastingEnvironment, errorCtx: Context) = error("ephemera:nothoth")
    }
}
