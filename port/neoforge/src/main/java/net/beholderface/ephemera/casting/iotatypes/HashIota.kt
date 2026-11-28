package net.beholderface.ephemera.casting.iotatypes

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.iota.BooleanIota
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.iota.Vec3Iota
import at.petrak.hexcasting.common.lib.hex.HexIotaTypes
import com.mojang.serialization.Codec
import com.mojang.serialization.MapCodec
import net.minecraft.core.UUIDUtil
import net.minecraft.nbt.ByteTag
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.DoubleTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.server.level.ServerLevel
import ram.talia.moreiotas.api.casting.iota.NativePayloadIota
import ram.talia.moreiotas.api.casting.iota.StringIota
import java.nio.ByteBuffer
import java.security.MessageDigest

class HashIota(val hashString: String) : Iota({ TYPE }) {
    override fun isTruthy(env: CastingEnvironment?) = true
    override fun toleratesOther(that: Iota) = that is HashIota && hashString == that.hashString
    override fun hashCode() = hashString.hashCode()

    override fun display(): Component {
        val color = ((ByteBuffer.wrap(hashString.toByteArray(Charsets.UTF_8).copyOf(4)).int + 0xffffff) / 2) and 0xffffff
        return Component.translatable("ephemera.iota.hashlabel", hashString).withColor(color)
    }

    companion object {
        private const val HASH_KEY = "hash_key"
        private val NATIVE = Codec.STRING.fieldOf(HASH_KEY).xmap(::HashIota, HashIota::hashString)
        private val LEGACY = NATIVE.codec().fieldOf("data")
        private val DISK = MapCodec.assumeMapUnsafe(Codec.withAlternative(NATIVE.codec(), LEGACY.codec()))

        @JvmField
        val TYPE = object : IotaType<HashIota>() {
            override fun codec() = DISK
            override fun streamCodec(): StreamCodec<RegistryFriendlyByteBuf, HashIota> =
                ByteBufCodecs.STRING_UTF8.map(::HashIota, HashIota::hashString).cast()
            override fun color() = 0xff990000.toInt()
        }

        fun of(iota: Iota, level: ServerLevel): HashIota {
            val container = CompoundTag()
            container.put("iotaData", payload(iota, level, true))
            container.putString("iotaType", HexIotaTypes.REGISTRY.getKey(iota.type).toString())
            val digest = MessageDigest.getInstance("SHA-256").digest(container.toString().toByteArray(Charsets.UTF_8))
            // Upstream interprets the digest bytes as UTF-8 text. Stored hashes and Intelligence's bits depend on it.
            return HashIota(String(digest, Charsets.UTF_8))
        }

        private fun payload(iota: Iota, level: ServerLevel, omitEntityName: Boolean): Tag = when (iota) {
            is DoubleIota -> DoubleTag.valueOf(iota.double)
            is BooleanIota -> ByteTag.valueOf(iota.bool)
            is Vec3Iota -> CompoundTag().apply {
                putDouble("x", iota.vec3.x)
                putDouble("y", iota.vec3.y)
                putDouble("z", iota.vec3.z)
            }
            is NullIota -> CompoundTag()
            is EntityIota -> CompoundTag().apply {
                store("uuid", UUIDUtil.CODEC, iota.entityId)
                if (!omitEntityName) {
                    val ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE)
                    iota.entityName?.let { name ->
                        net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, name)
                            .result().ifPresent { encoded -> putString("name", encoded.toString()) }
                    }
                }
            }
            is ListIota -> ListTag().apply {
                for (child in iota.list) add(CompoundTag().apply {
                    putString("hexcasting:type", HexIotaTypes.REGISTRY.getKey(child.type).toString())
                    put("hexcasting:data", payload(child, level, false))
                })
            }
            is StringIota -> iota.serialize()
            is NativePayloadIota -> iota.serialize()
            is HashIota -> CompoundTag().apply { putString(HASH_KEY, iota.hashString) }
            else -> {
                val ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE)
                val tag = IotaType.TYPED_CODEC.encodeStart(ops, iota).getOrThrow()
                if (tag is CompoundTag) {
                    tag.remove("type")
                    tag.get("data")?.copy() ?: tag
                } else tag
            }
        }
    }
}
