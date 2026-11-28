package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getEntity
import at.petrak.hexcasting.api.casting.getVec3
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapBadLocation
import at.petrak.hexcasting.api.casting.mishaps.MishapImmuneEntity
import at.petrak.hexcasting.api.casting.mishaps.MishapInvalidIota
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.mod.HexConfig
import at.petrak.hexcasting.api.mod.HexTags
import net.beholderface.ephemera.blocks.RelayIndexBlockEntity
import net.beholderface.ephemera.blocks.RelayTPDetectorBlock
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.NbtOps
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.phys.Vec3
import ram.talia.hexal.api.casting.eval.env.WispCastEnv
import ram.talia.hexal.api.linkable.ILinkable
import ram.talia.hexal.api.linkable.LinkableRegistry
import ram.talia.hexal.common.blocks.entity.BlockEntityRelay
import ram.talia.hexal.common.entities.BaseCastingWisp

object OpNodeIndex : ConstMediaAction {
    override val argc = 2
    override val mediaCost = MediaConstants.DUST_UNIT / 2

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val source = LinkableRegistry.linkableFromIota(args[0], env.world)
            ?: throw MishapInvalidIota.ofType(args[0], 1, "linkable")
        env.assertVecInRange(source.getPosition())
        val ops = env.world.registryAccess().createSerializationContext(NbtOps.INSTANCE)
        val sought = IotaType.TYPED_CODEC.encodeStart(ops, args[1]).result().orElse(null) ?: return listOf(NullIota())
        for (node in connectedNodes(source, 32)) {
            val position = BlockPos.containing(node.getPosition())
            for (dir in Direction.entries) {
                val index = env.world.getBlockEntity(position.relative(dir)) as? RelayIndexBlockEntity ?: continue
                if (IotaType.TYPED_CODEC.encodeStart(ops, index.storedIota).result().orElse(null) == sought) {
                    return node.asActionResult
                }
            }
        }
        return listOf(NullIota())
    }
}

object OpNetworkTeleport : SpellAction {
    override val argc = 3

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val entity = args.getEntity(env.world, 0, argc)
        env.assertEntityInRange(entity)
        val source = LinkableRegistry.linkableFromIota(args[1], env.world)
            ?: throw MishapInvalidIota.ofType(args[1], 1, "linkable")
        env.assertVecInRange(source.getPosition())
        if (entity.position().distanceTo(source.getPosition()) >= 8) {
            throw MishapBadLocation(entity.position(), "ephemera:inputrelaytprange")
        }
        if (!entity.canUsePortal(false) || entity.type.builtInRegistryHolder().`is`(HexTags.Entities.CANNOT_TELEPORT)) {
            throw MishapImmuneEntity(entity)
        }
        val destination = args.getVec3(2, argc)
        if (entity is LivingEntity && !HexConfig.server().canTeleportInThisDimension(env.world.dimension())) {
            throw MishapBadLocation(destination, "bad_dimension")
        }
        env.assertVecInWorld(destination)
        val output = connectedNodes(source, 32).filter { it.getPosition().distanceToSqr(destination) <= 16 }
            .minByOrNull { it.getPosition().distanceToSqr(destination) }
            ?: throw MishapBadLocation(destination, "ephemera:outputrelaytprange")
        val caster = (env as? WispCastEnv)?.wisp ?: env.castingEntity ?: throw MishapBadCaster()
        return SpellAction.Result(Spell(entity, destination, source, output), cost(entity, caster),
            listOf(ParticleSpray.burst(entity.position(), 2.0), ParticleSpray.burst(destination, 2.0)))
    }

    private fun cost(target: Entity, caster: Entity): Long {
        if (target == caster) return if (caster is BaseCastingWisp) MediaConstants.DUST_UNIT / 8 else MediaConstants.SHARD_UNIT
        val owner = if (caster is BaseCastingWisp) caster.caster else caster
        if (target is BaseCastingWisp && target.caster != null && target.caster == owner) return 3 * MediaConstants.SHARD_UNIT
        return if (target !is LivingEntity || target is ArmorStand) MediaConstants.DUST_UNIT else 3 * MediaConstants.SHARD_UNIT
    }

    private data class Spell(val entity: Entity, val destination: Vec3, val source: ILinkable, val output: ILinkable) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            entity.teleportTo(destination.x, destination.y, destination.z)
            if (output !is BlockEntityRelay) return
            for (node in listOf(source, output)) {
                val center = BlockPos.containing(node.getPosition())
                for (direction in Direction.entries) {
                    val position = center.relative(direction)
                    val state = env.world.getBlockState(position)
                    (state.block as? RelayTPDetectorBlock)?.notifyTeleport(state, env.world, position)
                }
            }
        }
    }
}
