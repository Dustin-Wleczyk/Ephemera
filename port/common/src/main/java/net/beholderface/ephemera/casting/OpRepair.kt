package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getItemEntity
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapBadCaster
import at.petrak.hexcasting.api.casting.mishaps.MishapBadItem
import at.petrak.hexcasting.api.casting.mishaps.MishapBadOffhandItem
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.api.utils.extractMedia
import net.minecraft.resources.Identifier
import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.Enchantments

internal object OpRepair : SpellAction {
    override val argc = 1
    private val whitelist = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("ephemera", "repairwhitelist"))
    private val blacklist = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("ephemera", "repairblacklist"))

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val source = args.getItemEntity(env.world, 0, argc)
        env.assertEntityInRange(source)
        val requiredMedia = extractMedia(source.item, drainForBatteries = true, simulate = true)
        if (requiredMedia <= 0) throw MishapBadItem.of(source, "media")

        val caster = env.castingEntity as? LivingEntity ?: throw MishapBadCaster()
        val target = caster.getItemInHand(env.otherHand)
        val mending = env.world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING)
        val eligible = target.`is`(whitelist) || EnchantmentHelper.getItemEnchantmentLevel(mending, target) > 0
        if (!target.isDamaged || !eligible || target.`is`(blacklist)) {
            throw MishapBadOffhandItem.of(target, "ephemera:repairable")
        }

        val quote = (target.damageValue / 5.0 * MediaConstants.DUST_UNIT).toLong().coerceAtMost(requiredMedia)
        return SpellAction.Result(Repair(source, target, quote), MediaConstants.SHARD_UNIT,
            listOf(ParticleSpray.burst(source.position(), 1.0, 16)))
    }

    private data class Repair(val source: ItemEntity, val target: ItemStack, val quote: Long) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            val extracted = extractMedia(source.item, quote, drainForBatteries = true).coerceAtMost(quote)
            val repaired = (extracted.toDouble() / MediaConstants.DUST_UNIT * 20).toInt()
            target.damageValue = (target.damageValue - repaired).coerceAtLeast(0)
        }
    }
}
