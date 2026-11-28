package net.beholderface.ephemera

import at.petrak.hexcasting.api.HexAPI
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.tick.ServerTickEvent
import ram.talia.hexal.common.entities.BaseWisp
import java.util.WeakHashMap

internal object WispRiding {
    private val damageType = ResourceKey.create(Registries.DAMAGE_TYPE, EphemeraNative.id("acceleration"))
    private val previousVelocity = WeakHashMap<ServerPlayer, Vec3>()
    private const val SAFE_CHANGE_PER_TICK = 9.8f * 10 / 20

    fun register() {
        NeoForge.EVENT_BUS.addListener(::tick)
    }

    private fun tick(event: ServerTickEvent.Post) {
        for (level in event.server.allLevels) {
            for (player in level.players()) {
                val current = HexAPI.instance().getEntityVelocitySpecial(player)
                val previous = previousVelocity.put(player, current) ?: continue
                if (player.vehicle !is BaseWisp) continue
                val excess = current.subtract(previous).length().toFloat() - SAFE_CHANGE_PER_TICK
                if (excess > 0) player.hurtServer(level, player.damageSources().source(damageType), excess * 5)
            }
        }
    }
}
