package net.beholderface.ephemera.items;

import at.petrak.hexcasting.common.lib.HexItems;
import net.beholderface.ephemera.EphemeraNative;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public class ConjuredArmorItem extends Item {
    public static final int DURABILITY = 65_536;
    private static final ResourceKey<Enchantment> SHAME =
            ResourceKey.create(Registries.ENCHANTMENT, EphemeraNative.id("shame"));
    private static final Map<ServerPlayer, Long> LAST_REFRESH = new WeakHashMap<>();
    private final EquipmentSlot wearableSlot;

    public ConjuredArmorItem(Properties properties, EquipmentSlot slot) {
        super(properties.durability(DURABILITY).setNoCombineRepair().rarity(Rarity.UNCOMMON)
                .component(DataComponents.EQUIPPABLE, Equippable.builder(slot)
                        .setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, EphemeraNative.id("media"))).build()));
        wearableSlot = slot;
    }

    public static void configure(ItemStack stack, int durability, Holder<MobEffect> effect, int amplifier) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.putInt("DurabilityOverride", durability);
            data.remove("storedstatus");
            if (effect != null) {
                var stored = new net.minecraft.nbt.CompoundTag();
                stored.putString("type", effect.unwrapKey().orElseThrow().identifier().toString());
                stored.putInt("level", amplifier);
                data.put("storedstatus", stored);
            }
        });
        stack.set(DataComponents.RARITY, effect == null ? Rarity.UNCOMMON : Rarity.RARE);
        stack.setDamageValue(stack.getMaxDamage() - durability);
    }

    public record StoredStatus(Holder<MobEffect> effect, int amplifier) { }

    public static StoredStatus storedStatus(ItemStack stack) {
        var stored = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getCompound("storedstatus");
        if (stored.isEmpty()) return null;
        var data = stored.get();
        var id = Identifier.tryParse(data.getStringOr("type", ""));
        if (id == null) return null;
        return BuiltInRegistries.MOB_EFFECT.get(id).map(holder ->
                new StoredStatus(holder, data.getIntOr("level", 0))).orElse(null);
    }

    private static int lifetime(ItemStack stack) {
        return Mth.clamp(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getIntOr("DurabilityOverride", stack.getMaxDamage()), 0, stack.getMaxDamage());
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel world, Entity entity, EquipmentSlot slot) {
        if (entity instanceof ServerPlayer player && player.getOffhandItem().is(HexItems.CREATIVE_UNLOCKER.get())) return;
        if (!(entity instanceof ServerPlayer player) || player.getItemBySlot(wearableSlot) != stack
                || stack.getDamageValue() < stack.getMaxDamage() - lifetime(stack)) {
            dissolve(stack, world, entity);
            return;
        }
        long time = world.getGameTime();
        if (time % 20 != 0) return;
        var status = storedStatus(stack);
        int damage = status == null ? 1 : status.amplifier + 2;
        if (status != null && time % 100 == 0 && damage <= stack.getMaxDamage() - stack.getDamageValue()
                && LAST_REFRESH.getOrDefault(player, -1L) != time) {
            LAST_REFRESH.put(player, time);
            var active = player.getEffect(status.effect);
            if (active != null && active.getAmplifier() < status.amplifier) player.removeEffect(status.effect);
            player.addEffect(new MobEffectInstance(status.effect, 200, status.amplifier, false, false, true));
        }

        var enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (!enchants.isEmpty() && (enchants.keySet().size() != 1 || !enchants.keySet().iterator().next().is(SHAME))) {
            var curse = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(SHAME);
            var replaced = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            replaced.set(curse, 1);
            EnchantmentHelper.setEnchantments(stack, replaced.toImmutable());
        }
        if (player.isCreative()) {
            stack.setDamageValue(stack.getDamageValue() + damage);
            if (stack.getDamageValue() >= stack.getMaxDamage()) dissolve(stack, world, player);
        } else {
            stack.hurtAndBreak(damage, player, wearableSlot);
        }
    }

    private static void dissolve(ItemStack stack, ServerLevel world, Entity entity) {
        stack.setCount(0);
        if (entity instanceof Player) world.playSound(null, entity.blockPosition(), SoundEvents.ITEM_BREAK.value(),
                entity.getSoundSource(), 1, 1);
    }

    @Override
    public InteractionResult use(Level world, Player user, InteractionHand hand) {
        if (world instanceof ServerLevel server) dissolve(user.getItemInHand(hand), server, user);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream().noneMatch(holder -> holder.is(SHAME));
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13 * remainingFraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(0.75f, remainingFraction(stack), 1);
    }

    private static float remainingFraction(ItemStack stack) {
        int lifetime = lifetime(stack);
        return lifetime == 0 ? 0 : Mth.clamp((stack.getMaxDamage() - stack.getDamageValue()) / (float) lifetime, 0, 1);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                Consumer<Component> addLine, TooltipFlag flags) {
        var status = storedStatus(stack);
        if (status != null) addLine.accept(Component.translatable("item.ephemeral.media_armor.tooltip.1",
                status.effect.value().getDisplayName(), status.amplifier + 1).withColor(48_831));
    }
}
