package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.getList
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.DoubleIota
import at.petrak.hexcasting.api.casting.iota.EntityIota
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.ListIota
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import net.beholderface.ephemera.casting.iotatypes.HashIota
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.phys.AABB
import ram.talia.hexal.api.casting.eval.env.WispCastEnv
import ram.talia.moreiotas.api.casting.iota.EntityTypeIota
import ram.talia.moreiotas.api.casting.iota.StringIota
import java.nio.ByteBuffer
import java.util.function.Predicate

object OpHash : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment) = listOf(HashIota.of(args[0], env.world))
}

object OpHashBits : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val hash = args[0] as? HashIota ?: throw MishapInvalidIota.ofType(args[0], 0, "hash")
        val bytes = hash.hashString.toByteArray(Charsets.UTF_8)
        val chunks = buildList {
            for (i in bytes.indices) {
                if (i % 4 == 0 && i < bytes.size - 3) add(DoubleIota(ByteBuffer.wrap(bytes, i, 4).int.toDouble()))
                else if (i == 60) {
                    val end = minOf(bytes.size, i + 2)
                    val tail = ByteArray(4)
                    bytes.copyInto(tail, 4 - (end - i), i, end)
                    add(DoubleIota(ByteBuffer.wrap(tail).int.toDouble()))
                }
            }
        }
        return listOf(ListIota(chunks))
    }
}

object OpGetProperties : ConstMediaAction {
    override val argc = 1
    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val target = args.getBlockPos(0, argc)
        env.assertVecInRange(args.getVec3(0, argc))
        val keys = env.world.getBlockState(target).properties.map { StringIota.make(it.name) }
        return listOf(ListIota(keys))
    }
}

object OpFilteredEntityRaycast : ConstMediaAction {
    override val argc = 3
    override val mediaCost = MediaConstants.DUST_UNIT / 50

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val types = args.getList(0, argc).map {
            (it as? EntityTypeIota)?.entityType
                ?: throw MishapInvalidIota(args[0], 2, Component.translatable("ephemera.mishap.entitytypelistplease"))
        }.toSet()
        val origin = args.getVec3(1, argc)
        val end = Action.raycastEnd(origin, args.getVec3(2, argc))
        env.assertVecInRange(origin)
        val caster = (env as? WispCastEnv)?.wisp ?: env.castingEntity ?: return listOf(NullIota())
        val resistance = env.world.registryAccess().lookupOrThrow(Registries.MOB_EFFECT)
            .get(ResourceKey.create(Registries.MOB_EFFECT, Identifier.parse("oneironaut:detection_resistance"))).orElse(null)
        val predicate = Predicate<Entity> { it.type in types &&
            (resistance == null || it !is LivingEntity || !it.hasEffect(resistance)) }
        val hit = ProjectileUtil.getEntityHitResult(caster, origin, end, AABB(origin, end), predicate, 1_000_000.0)
        return listOf(hit?.entity?.takeIf(env::isEntityInRange)?.let(::EntityIota) ?: NullIota())
    }
}
