package net.beholderface.ephemera.casting

import at.petrak.hexcasting.api.casting.ParticleSpray
import at.petrak.hexcasting.api.casting.RenderedSpell
import at.petrak.hexcasting.api.casting.castables.SpellAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getPlayer
import at.petrak.hexcasting.api.casting.getPositiveInt
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.mishaps.MishapDisallowedSpell
import at.petrak.hexcasting.api.misc.MediaConstants
import net.beholderface.ephemera.EphemeraNative
import net.beholderface.ephemera.casting.iotatypes.PotionIota
import net.beholderface.ephemera.items.ConjuredArmorItem
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.TagKey
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.EquipmentSlotGroup
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.component.ItemAttributeModifiers
import kotlin.math.pow

internal object OpMageArmor : SpellAction {
    override val argc = 5
    private val blacklist = TagKey.create(Registries.MOB_EFFECT, EphemeraNative.id("armor_blacklist"))
    private val defense = mapOf(EquipmentSlot.FEET to 0.375, EquipmentSlot.LEGS to 0.75,
        EquipmentSlot.CHEST to 1.0, EquipmentSlot.HEAD to 0.375)

    override fun execute(args: List<Iota>, env: CastingEnvironment): SpellAction.Result {
        val target = args.getPlayer(env.world, 0, argc)
        val durability = args.getPositiveInt(1, argc).coerceAtMost(ConjuredArmorItem.DURABILITY)
        val strength = args.getPositiveInt(2, argc).coerceIn(1, 10)
        val effect = (args[3] as? PotionIota)?.effect
        if (effect != null && effect.`is`(blacklist)) throw MishapDisallowedSpell("ephemera:blacklist", EphemeraNative.id("magearmor"))
        if (effect != null && effect.value().isInstantaneous) throw MishapDisallowedSpell("ephemera:instant", EphemeraNative.id("magearmor"))
        val amplifier = if (effect == null) 0 else {
            val max = if (effect == MobEffects.RESISTANCE) 3 else 7
            (args.getPositiveInt(4, argc) - 1).coerceIn(0, max)
        }
        val affected = defense.keys.count {
            val equipped = target.getItemBySlot(it)
            equipped.isEmpty || equipped.item is ConjuredArmorItem
        }
        val effectStrength = amplifier + 1
        val baseCost = ((strength.toDouble().pow(1.5) * (durability / 60.0) / 4) * affected)
            .coerceIn(effectStrength * 5.0, (Int.MAX_VALUE - 1).toDouble()).toLong()
        val cost = if (effect == null) baseCost else baseCost * (effectStrength + 2)
        val media = cost.coerceAtMost(Long.MAX_VALUE / MediaConstants.DUST_UNIT) * MediaConstants.DUST_UNIT
        return SpellAction.Result(Armor(target, durability, strength, effect, amplifier), media,
            listOf(ParticleSpray.cloud(target.position(), 2.0)))
    }

    private data class Armor(val player: ServerPlayer, val durability: Int, val strength: Int,
                             val effect: Holder<MobEffect>?, val amplifier: Int) : RenderedSpell {
        override fun cast(env: CastingEnvironment) {
            for ((slot, multiplier) in defense) {
                val equipped = player.getItemBySlot(slot)
                val stack = when {
                    equipped.isEmpty -> EphemeraNative.conjuredArmor.getValue(slot).get().defaultInstance
                    equipped.item is ConjuredArmorItem -> equipped
                    else -> continue
                }
                val group = EquipmentSlotGroup.bySlot(slot)
                val attributes = ItemAttributeModifiers.builder()
                    .add(Attributes.ARMOR, modifier("armor", slot, (strength * multiplier).coerceAtLeast(1.0)), group)
                if (strength >= 6) attributes.add(Attributes.ARMOR_TOUGHNESS,
                    modifier("toughness", slot, strength * 0.375), group)
                if (strength >= 8) attributes.add(Attributes.KNOCKBACK_RESISTANCE,
                    modifier("knockback", slot, strength * 0.015), group)
                stack.set(DataComponents.ATTRIBUTE_MODIFIERS, attributes.build())
                ConjuredArmorItem.configure(stack, durability, effect, amplifier)
                if (equipped.isEmpty) player.setItemSlot(slot, stack)
            }
        }

        private fun modifier(attribute: String, slot: EquipmentSlot, value: Double) =
            AttributeModifier(EphemeraNative.id("${attribute}/${slot.name.lowercase(java.util.Locale.ROOT)}"), value,
                AttributeModifier.Operation.ADD_VALUE)
    }
}
