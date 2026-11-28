package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPlayer
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.UUID
import java.util.WeakHashMap
import kotlin.math.sqrt

private object RevealHistory {
    private const val WINDOW = 20L * 60
    private val history = WeakHashMap<MinecraftServer, MutableMap<UUID, Long>>()

    @Synchronized
    private fun entries(server: MinecraftServer) = history.getOrPut(server, ::HashMap)

    fun cost(server: MinecraftServer, recipient: UUID): Long {
        val sent = entries(server)[recipient] ?: return MediaConstants.DUST_UNIT / 10
        val elapsed = server.overworld().gameTime - sent
        if (elapsed !in 0..WINDOW) return MediaConstants.DUST_UNIT / 10
        val offset = (elapsed - WINDOW) / 10.0
        val dust = (10.0 - sqrt(120.0 * 120.0 - offset * offset) / 12.0).coerceAtLeast(0.1)
        return (dust * MediaConstants.DUST_UNIT).toLong()
    }

    fun record(server: MinecraftServer, recipient: UUID) {
        val now = server.overworld().gameTime
        val entries = entries(server)
        entries.values.removeIf { now - it > WINDOW }
        entries[recipient] = now
    }

    fun clear(server: MinecraftServer, recipient: UUID) {
        entries(server).remove(recipient)
    }
}

internal object OpGetRevealCost : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val target = args.getPlayer(env.world, 0, argc)
        return listOf(DoubleIota(RevealHistory.cost(env.world.server, target.uuid).toDouble() / MediaConstants.DUST_UNIT))
    }
}

internal object OpRevealToOther : SpellAction {
    override val argc = 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val target = args.getPlayer(env.world, 0, argc)
        val value = args[1]
        val display = value.display()
        if (display.string.length > 255) {
            throw MishapInvalidIota(value, 0, Component.translatable("ephemera.mishap.toolongiota"))
        }
        val cost = RevealHistory.cost(env.world.server, target.uuid)
        return SpellAction.Result(Reveal(target, display, value !is EntityIota && display.string.startsWith('"')),
            cost, listOf(ParticleSpray.burst(target.position(), 2.0, 16)))
    }

    private data class Reveal(val target: ServerPlayer, val display: Component, val alreadyQuoted: Boolean) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            val name = env.castingEntity?.name ?: Component.translatable("text.ephemera.nosender")
            val quote = if (alreadyQuoted) "" else "\""
            val message = Component.translatable("text.ephemera.revealIntroduction", name).withStyle(ChatFormatting.GREEN)
                .append(Component.literal(quote).withStyle(ChatFormatting.DARK_GREEN))
                .append(display)
                .append(Component.literal(quote).withStyle(ChatFormatting.DARK_GREEN))
            RevealHistory.record(env.world.server, target.uuid)
            target.sendSystemMessage(message)
        }
    }
}

internal object OpClearRevealCost : SpellAction {
    override val argc = 0

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val spell = object : RenderedSpell {
            override fun cast(env: CastingEnvironment) {
                val recipient = env.castingEntity?.uuid ?: return
                RevealHistory.clear(env.world.server, recipient)
            }
        }
        return SpellAction.Result(spell, MediaConstants.DUST_UNIT / 10, emptyList())
    }
}
