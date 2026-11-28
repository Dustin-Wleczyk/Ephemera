package net.beholderface.ephemera.casting.iotatypes

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import com.mojang.serialization.Codec
import com.mojang.serialization.MapCodec
import net.beholderface.ephemera.EphemeraNative
import net.minecraft.core.Holder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.entity.LivingEntity

class MissingEffect : MobEffect(MobEffectCategory.NEUTRAL, 0xaa0000) {
    override fun shouldApplyEffectTickThisTick(duration: Int, amplifier: Int) = true
    override fun applyEffectTick(level: ServerLevel, entity: LivingEntity, amplifier: Int) = false
}

class PotionIota(val effect: Holder<MobEffect>) : Iota({ TYPE }) {
    private fun id() = effect.unwrapKey().orElseThrow().identifier()
    override fun display(): Component = effect.value().displayName.copy().withColor(effect.value().color)
    override fun toleratesOther(that: Iota) = that is PotionIota && id() == that.id()
    override fun hashCode() = id().hashCode()
    override fun isTruthy(env: CastingEnvironment?) = true

    companion object {
        private fun fromId(id: Identifier) = PotionIota(BuiltInRegistries.MOB_EFFECT.get(id)
            .orElse(EphemeraNative.MISSING_EFFECT))

        private val NATIVE = Identifier.CODEC.fieldOf("potion_key").xmap(::fromId, PotionIota::id)
        private val DISK = MapCodec.assumeMapUnsafe(Codec.withAlternative(NATIVE.codec(), NATIVE.codec().fieldOf("data").codec()))

        @JvmField
        val TYPE = object : IotaType<PotionIota>() {
            override fun codec() = DISK
            override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, PotionIota> =
                Identifier.STREAM_CODEC.map(::fromId, PotionIota::id).cast()
            override fun color() = 0xff5555ff.toInt()
        }
    }
}
