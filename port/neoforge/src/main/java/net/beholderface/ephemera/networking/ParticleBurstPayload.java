package net.beholderface.ephemera.networking;

import at.petrak.hexcasting.api.pigment.FrozenPigment;
import at.petrak.hexcasting.common.particles.ConjureParticleOptions;
import net.beholderface.ephemera.EphemeraNative;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public record ParticleBurstPayload(Vec3 origin, Vec3 direction, double positionSpread, double speedSpread,
                                   FrozenPigment pigment) implements CustomPacketPayload {
    public static final Type<ParticleBurstPayload> TYPE = new Type<>(EphemeraNative.id("particleburst"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ParticleBurstPayload> STREAM_CODEC = StreamCodec.composite(
            Vec3.STREAM_CODEC, ParticleBurstPayload::origin,
            Vec3.STREAM_CODEC, ParticleBurstPayload::direction,
            ByteBufCodecs.DOUBLE, ParticleBurstPayload::positionSpread,
            ByteBufCodecs.DOUBLE, ParticleBurstPayload::speedSpread,
            FrozenPigment.STREAM_CODEC, ParticleBurstPayload::pigment,
            ParticleBurstPayload::new);

    @Override
    public Type<ParticleBurstPayload> type() {
        return TYPE;
    }

    public void handleClient() {
        ClientHandler.render(this);
    }

    private static class ClientHandler {
        private static void render(ParticleBurstPayload message) {
            var world = Minecraft.getInstance().level;
            if (world == null) return;

            var random = world.getRandom();
            float phase = random.nextFloat() * 16_384;
            var sample = new Vec3(random.nextFloat(), random.nextFloat(), random.nextFloat()).scale(random.nextFloat() * 3);
            var color = message.pigment.getColorProvider().getColor(phase, sample);
            var particle = new ConjureParticleOptions(color);
            for (int i = 0; i < 16; i++) {
                Vec3 pos = jitter(message.origin, random, message.positionSpread);
                Vec3 speed = jitter(message.direction, random, message.speedSpread);
                world.addParticle(particle, pos.x, pos.y, pos.z, speed.x, speed.y, speed.z);
            }
        }

        private static Vec3 jitter(Vec3 base, RandomSource random, double spread) {
            return base.add(random.nextGaussian() * spread, random.nextGaussian() * spread, random.nextGaussian() * spread);
        }
    }
}
