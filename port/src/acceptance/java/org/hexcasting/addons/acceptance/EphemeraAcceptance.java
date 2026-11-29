package org.hexcasting.addons.acceptance;

import net.neoforged.neoforge.server.ServerLifecycleHooks;
import java.util.Objects;
import at.petrak.hexcasting.common.casting.PatternRegistryManifest;
import at.petrak.hexcasting.api.mod.HexTags;
import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.pigment.FrozenPigment;
import at.petrak.hexcasting.common.blocks.entity.BlockEntityConjured;
import net.minecraft.world.item.DyeColor;
import ram.talia.moreiotas.api.casting.iota.ItemTypeIota;
import io.netty.buffer.Unpooled;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.beholderface.ephemera.casting.iotatypes.HashIota;
import net.beholderface.ephemera.casting.iotatypes.PotionIota;
import net.beholderface.ephemera.networking.ParticleBurstPayload;
import net.beholderface.ephemera.items.ConjuredArmorItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import at.petrak.hexcasting.api.casting.iota.BooleanIota;
import at.petrak.hexcasting.forge.casting.CastingPlayerData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import ram.talia.moreiotas.api.casting.iota.EntityTypeIota;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import at.petrak.hexcasting.api.HexRegistries;
import at.petrak.hexcasting.api.casting.ActionRegistryEntry;
import at.petrak.hexcasting.api.casting.eval.env.StaffCastEnv;
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage;
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM;
import at.petrak.hexcasting.api.casting.iota.*;
import at.petrak.hexcasting.api.casting.math.HexDir;
import at.petrak.hexcasting.api.casting.math.HexPattern;
import at.petrak.hexcasting.api.misc.MediaConstants;
import at.petrak.hexcasting.api.utils.TreeList;
import at.petrak.hexcasting.common.items.magic.ItemMediaHolder;
import at.petrak.hexcasting.common.lib.HexItems;
import com.mojang.authlib.GameProfile;
import net.beholderface.ephemera.EphemeraNative;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;
import ram.talia.hexal.HexalNative;
import ram.talia.hexal.common.entities.TickingWisp;
import ram.talia.hexal.common.entities.WanderingWisp;
import ram.talia.moreiotas.api.casting.iota.StringIota;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod("ephemera_acceptance")
public final class EphemeraAcceptance {
    private static final BlockPos FIRST = new BlockPos(5, 81, 5);
    private static final BlockPos SECOND = FIRST.east(5);
    private static final BlockPos INDEX = SECOND.south();
    private static final BlockPos DETECTOR_IN = FIRST.north();
    private static final BlockPos DETECTOR_OUT = SECOND.north();
    private static final BlockPos DOOR = FIRST.south(4);
    private static final BlockPos HASH_CHEST = FIRST.south(6);
    private static final Vec3 DESTINATION = Vec3.atCenterOf(SECOND.above());
    private static final String NODE_NAME = "Ephemera relay node";
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("EphemeraAcceptance");
    private boolean restoring;
    private ServerPlayer armorWearer;

    public EphemeraAcceptance() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            var level = event.getServer().overworld();
            level.setChunkForced(0, 0, true);
            level.getChunk(0, 0);
            restoring = Files.exists(FMLPaths.GAMEDIR.get().resolve("capture.txt"));
            if (!restoring) {
                var relay = HexalNative.Companion.getRELAY().get().defaultBlockState();
                var detector = EphemeraNative.Companion.getDETECTOR().get().defaultBlockState();
                level.setBlockAndUpdate(FIRST, relay);
                level.setBlockAndUpdate(SECOND, relay);
                level.setBlockAndUpdate(INDEX, EphemeraNative.Companion.getINDEX().get().defaultBlockState());
                level.setBlockAndUpdate(DETECTOR_IN, detector);
                level.setBlockAndUpdate(DETECTOR_OUT, detector);
                level.setBlockAndUpdate(HASH_CHEST, Blocks.CHEST.defaultBlockState());
                level.setBlock(DOOR, Blocks.OAK_DOOR.defaultBlockState()
                        .setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.RIGHT), 2);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            var tick = event.getServer().getTickCount();
            // This fixture player has no live connection tick. Run the same player tick the connection calls.
            if (armorWearer != null) armorWearer.doTick();
            if (tick == 10 || tick == 115) run(event, tick);
        });
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @SuppressWarnings("unchecked")
    private static HexPattern pattern(String name) {
        var actions = (Registry<ActionRegistryEntry>) BuiltInRegistries.REGISTRY.getValue(HexRegistries.ACTION.identifier());
        var action = actions.get(Identifier.parse(name)).orElseThrow();
        if (!action.is(HexTags.Actions.PER_WORLD_PATTERN)) {
            return action.value().prototype();
        }
        var world = ServerLifecycleHooks.getCurrentServer().overworld();
        return Objects.requireNonNull(PatternRegistryManifest.getCanonicalStrokesPerWorld(action.key(), world));
    }

    private static TreeList<Iota> cast(ServerPlayer player, String name, boolean expected, Iota... args) {
        return cast(player, pattern(name), expected, args);
    }

    private static TreeList<Iota> cast(ServerPlayer player, HexPattern action, boolean expected, Iota... args) {
        var image = new CastingImage(TreeList.from(List.of(args)), 0, TreeList.empty(), false, false, 0, Map.of());
        var vm = new CastingVM(image, new StaffCastEnv(player, InteractionHand.MAIN_HAND));
        var result = vm.queueExecuteAndWrapIotas(List.of(new PatternIota(action)), player.level());
        check(result.getResolutionType().getSuccess() == expected, action + " resolved " + result.getResolutionType());
        return vm.getImage().getStack();
    }

    private static ServerPlayer player(ServerLevel world, String name) {
        var id = UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var player = new ServerPlayer(world.getServer(), world, new GameProfile(id, name), ClientInformation.createDefault());
        player.connection = FakePlayerFactory.getMinecraft(world).connection;
        player.connection.markClientLoaded();
        player.setPos(5.5, 82, 6.5);
        world.addNewPlayer(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HexItems.STAFF_OAK.get()));
        player.getInventory().setItem(10, ItemMediaHolder.withMedia(new ItemStack(HexItems.BATTERY.get()),
                100 * MediaConstants.DUST_UNIT, 100 * MediaConstants.DUST_UNIT));
        return player;
    }

    private static Vec3Iota pos(BlockPos pos) {
        return new Vec3Iota(Vec3.atCenterOf(pos));
    }

    private static void verifyWisp(ServerLevel world, ServerPlayer owner) {
        var spawn = new Vec3(6, 82.5, 6.5);
        var program = new ListIota(List.of(new PatternIota(HexPattern.fromAngleString("qqqaw", HexDir.WEST)),
                new DoubleIota(1000), new PatternIota(pattern("hexal:wisp/trigger/tick"))));
        cast(owner, "hexal:wisp/summon/ticking", true, program, new Vec3Iota(spawn), new DoubleIota(5));
        var wisp = world.getEntitiesOfClass(TickingWisp.class, AABB.ofSize(spawn, 1, 1, 1)).getFirst();
        var foreign = player(world, "ForeignWispRider");
        cast(foreign, "ephemera:ridewisp", false, new EntityIota(wisp));
        check(foreign.getVehicle() == null, "foreign owner does not mount the Hexal cyclic wisp");

        var battery = HexAPI.instance().findMediaHolder(owner.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(owner, "ephemera:ridewisp", true, new EntityIota(wisp));
        check(owner.getVehicle() == wisp && battery.getMedia() == before - MediaConstants.SHARD_UNIT,
                "real owner rides the Hexal entity for a shard");
        check(cast(owner, "ephemera:getmount", true, new EntityIota(owner)).getLast() instanceof EntityIota mount
                && mount.getEntity(world) == wisp, "mount query returns actual Hexal wisp");
        var riders = (ListIota) cast(owner, "ephemera:getrider", true, new EntityIota(wisp)).getLast();
        check(riders.getList().size() == 1 && ((EntityIota) riders.getList().getFirst()).getEntity(world) == owner,
                "rider query returns actual player");
        cast(owner, "ephemera:dismount", true);
        check(owner.getVehicle() == null, "registered dismount removes the passenger");

        var wanderer = new WanderingWisp(world, owner.position().add(1, 0, 0));
        check(world.addFreshEntity(wanderer), "genuine wandering provider");
        cast(owner, "ephemera:ridewisp", true, new EntityIota(wanderer));
        check(owner.getVehicle() == wanderer, "wild wisp accepts rider");
        cast(owner, "ephemera:dismount", true);
        owner.setPos(5.5, 82, 6.5);
    }

    private void verifyHashAndFilter(ServerLevel world, ServerPlayer player) throws Exception {
        var datum = new DoubleIota(3.5);
        var fresh = (HashIota) cast(player, "ephemera:hash", true, datum).getLast();
        var expected = java.security.MessageDigest.getInstance("SHA-256").digest(
                "{iotaData:3.5d,iotaType:\"hexcasting:double\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        check(fresh.getHashString().equals(new String(expected, java.nio.charset.StandardCharsets.UTF_8)),
                "primitive hash matches the original NBT digest");
        check(fresh.equals(cast(player, "ephemera:hash", true, new DoubleIota(3.5)).getLast())
                && !fresh.equals(cast(player, "ephemera:hash", true, new DoubleIota(3.6)).getLast()), "hash equality");
        var hashBits = (ListIota) cast(player, "ephemera:hashbits", true, fresh).getLast();
        var firstWord = java.nio.ByteBuffer.wrap(fresh.getHashString().getBytes(java.nio.charset.StandardCharsets.UTF_8)).getInt();
        check(hashBits.getList().getFirst().equals(new DoubleIota(firstWord)), "original signed hash bit groups");
        var chest = (ChestBlockEntity) world.getBlockEntity(HASH_CHEST);
        if (restoring) {
            check(fresh.equals(HexAPI.instance().findIotaHolder(chest.getItem(0)).readIota()), "real focus restores original hash");
        } else {
            var focus = new ItemStack(HexItems.FOCUS.get());
            check(HexAPI.instance().findIotaHolder(focus).writeIota(fresh, false), "hash saved through native focus");
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
            try {
                ItemStack.STREAM_CODEC.encode(buffer, focus);
                var restored = HexAPI.instance().findIotaHolder(ItemStack.STREAM_CODEC.decode(buffer)).readIota();
                check(fresh.equals(restored) && buffer.readableBytes() == 0, "hash wire round trip");
            } finally {
                buffer.release();
            }
            chest.setItem(0, focus);

            var properties = (ListIota) cast(player, "ephemera:getproperties", true, pos(DOOR)).getLast();
            check(properties.getList().stream().anyMatch(iota -> iota instanceof StringIota s && s.getString().equals("hinge")),
                    "native properties return real MoreIotas names");
            var origin = new Vec3(5.5, 82.4, 12.5);
            var chicken = EntityTypes.CHICKEN.create(world, EntitySpawnReason.COMMAND);
            var pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
            chicken.setPos(7.5, 82, 12.5);
            pig.setPos(9.5, 82, 12.5);
            check(world.addFreshEntity(chicken) && world.addFreshEntity(pig), "real nearer chicken and farther pig added");
            var looked = cast(player, "ephemera:filteredentityraycast", true,
                    new ListIota(List.of(new EntityTypeIota(EntityTypes.PIG))), new Vec3Iota(origin),
                    new Vec3Iota(new Vec3(1, 0.01, 0.01))).getLast();
            check(looked instanceof EntityIota hit && hit.getEntity(world) == pig, "real MoreIotas filter skips nearer chicken");
        }
    }

    private static void verifyFlight(ServerLevel world) {
        var caster = player(world, "EphemeraFlight");
        var self = new EntityIota(caster);
        check(cast(caster, "ephemera:getflight/type", true, self).getLast() instanceof NullIota,
                "a player without Hex flight has no flight type");

        cast(caster, "hexcasting:flight/time", true, self, new DoubleIota(5));
        check(caster.getAbilities().mayfly
                && cast(caster, "ephemera:getflight/type", true, self).getLast().equals(new BooleanIota(false))
                && cast(caster, "ephemera:getflight/remaining", true, self).getLast().equals(new DoubleIota(5)),
                "Ephemera reads actual base timed flight in seconds");
        var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
        long before = battery.getMedia();
        caster.getAbilities().flying = true;
        cast(caster, "ephemera:cancelflight", true);
        check(before - battery.getMedia() == MediaConstants.DUST_UNIT / 10
                && CastingPlayerData.getFlight(caster) == null && !caster.getAbilities().mayfly
                && !caster.getAbilities().flying, "paid cancel clears survival flight and active flying");

        cast(caster, "hexcasting:flight/range", true, self, new DoubleIota(8));
        caster.setPos(caster.position().add(3, 5, 4));
        check(cast(caster, "ephemera:getflight/type", true, self).getLast().equals(new BooleanIota(true))
                && cast(caster, "ephemera:getflight/remaining", true, self).getLast().equals(new DoubleIota(3)),
                "anchorite range uses horizontal distance at any altitude");
        caster.getInventory().setItem(10, ItemStack.EMPTY);
        cast(caster, "ephemera:cancelflight", false);
        check(CastingPlayerData.getFlight(caster) != null && caster.getAbilities().mayfly,
                "unfunded cancel preserves actual base flight");
        world.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
    }

    private static void verifyRepair(ServerLevel world) {
        var caster = player(world, "EphemeraRepair");
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        var mending = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
        pick.enchant(mending, 1);
        pick.setDamageValue(50);
        caster.setItemInHand(InteractionHand.OFF_HAND, pick);
        check(cast(caster, "ephemera:getdurabilitymainhand", true).getLast()
                    .equals(new DoubleIota(pick.getMaxDamage() - 50))
                && cast(caster, "ephemera:getdurabilityoffhand", true).getLast() instanceof NullIota,
                "durability patterns preserve their original casting-hand-relative mapping");
        var dust = new ItemEntity(world, caster.getX(), caster.getY(), caster.getZ(),
                new ItemStack(HexItems.AMETHYST_DUST.get()));
        check(world.addFreshEntity(dust), "real item entity supplies repair media");
        var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(caster, "ephemera:repair", true, new EntityIota(dust));
        check(pick.getDamageValue() == 30 && dust.getItem().isEmpty()
                && before - battery.getMedia() == MediaConstants.SHARD_UNIT,
                "repair applies the original partial conversion and separate shard casting cost");

        var stone = new ItemEntity(world, caster.getX(), caster.getY(), caster.getZ(), new ItemStack(Items.STONE));
        check(world.addFreshEntity(stone), "real non-media item");
        cast(caster, "ephemera:repair", false, new EntityIota(stone));
        check(pick.getDamageValue() == 30 && stone.getItem().is(Items.STONE), "repair rejects non-media");
        world.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
    }

    private static void verifyThoth(ServerPlayer caster) {
        var count = new PatternIota(pattern("ephemera:thothcount"));
        var yoink = new PatternIota(pattern("ephemera:thothyoink"));
        check(cast(caster, "ephemera:thothcount", true).getLast().equals(new DoubleIota(-1)),
                "Thoth count outside iteration returns its missing-frame sentinel");
        cast(caster, "ephemera:thothyoink", false);

        var nestedCode = new ListIota(List.of(yoink, count));
        var data = new ListIota(List.of(nestedCode, nestedCode));
        var body = new ListIota(List.of(new PatternIota(pattern("hexcasting:eval")), count));
        var forEach = HexPattern.fromAngleString("waaddw", HexDir.SOUTH_EAST);
        var result = (ListIota) cast(caster, forEach, true, data, body).getLast();
        var output = result.getList();
        check(output.size() == 5 && output.getFirst() instanceof NullIota
                && output.get(1).equals(new DoubleIota(0)) && output.get(2).equals(new DoubleIota(0))
                && output.get(3).equals(new DoubleIota(2)) && output.get(4).equals(new DoubleIota(2)),
                "empty Thoth leaves both nested frames intact, populated Thoth removes one value and preserves their order");
    }

    private static void verifyInspection(ServerLevel world, ServerPlayer caster) {
        var number = new DoubleIota(4);
        var nested = new ListIota(List.of(number, new ListIota(List.of(number, number))));
        check(cast(caster, "ephemera:getiotasize", true, nested).getLast().equals(new DoubleIota(nested.size())),
                "nested iota uses the base recursive size");
        var deep = cast(caster, "ephemera:getstacksizedeep", true, nested, number);
        check(deep.getFirst().equals(nested) && deep.get(1).equals(number)
                && deep.getLast().equals(new DoubleIota(nested.size() + number.size())),
                "deep stack size preserves inputs and counts nested iotas");
        var random = cast(caster, "ephemera:gaussianrand", true).getLast();
        check(random instanceof DoubleIota n && Double.isFinite(n.getDouble()), "native Gaussian gives a finite number");

        var block = BlockPos.containing(caster.position()).offset(0, 1, 2);
        world.setBlockAndUpdate(block, Blocks.STONE_SLAB.defaultBlockState());
        var origin = Vec3.atLowerCornerOf(block);
        check(cast(caster, "ephemera:collisionprobe", true, new Vec3Iota(origin.add(0.5, 0.5, 0.5)))
                    .getLast().equals(new BooleanIota(true))
                && cast(caster, "ephemera:collisionprobe", true, new Vec3Iota(origin.add(0.5, 0.75, 0.5)))
                    .getLast().equals(new BooleanIota(false)),
                "probe includes the slab boundary and excludes the empty upper half");
    }

    private void verifyFrame(ServerLevel world) {
        var caster = player(world, "EphemeraFrame");
        var block = new BlockPos(3, 82, 8);
        var center = Vec3.atCenterOf(block);
        ItemFrame frame;
        if (restoring) {
            frame = world.getEntitiesOfClass(ItemFrame.class, AABB.ofSize(center, 1.5, 1.5, 1.5)).getFirst();
            check(cast(caster, "ephemera:readframerotation", true, new EntityIota(frame)).getLast()
                    .equals(new DoubleIota(6)), "runtime reads the saved native frame rotation");
        } else {
            world.setBlockAndUpdate(block.south(), Blocks.STONE.defaultBlockState());
            frame = new ItemFrame(world, block, Direction.NORTH);
            frame.setItem(new ItemStack(Items.STICK));
            check(frame.survives() && world.addFreshEntity(frame), "a real mounted frame");
            var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
            long before = battery.getMedia();
            cast(caster, "ephemera:setframerotation", true, new EntityIota(frame), new DoubleIota(6));
            check(frame.getRotation() == 6 && before - battery.getMedia() == MediaConstants.DUST_UNIT / 10,
                    "rotate actual frame using exact price");
        }
        cast(caster, "ephemera:setframerotation", false, new EntityIota(frame), new DoubleIota(8));
        caster.getInventory().setItem(10, ItemStack.EMPTY);
        cast(caster, "ephemera:setframerotation", false, new EntityIota(frame), new DoubleIota(2));
        check(frame.getRotation() == 6, "invalid or unfunded rotations preserve frame");
        cast(caster, "ephemera:no", false, new Vec3Iota(center));
        check(frame.getRotation() == 6 && frame.getItem().is(Items.STICK), "original mishap leaves the world intact");
        world.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
    }

    private static void verifyReveal(ServerLevel world, ServerPlayer caster) {
        var messages = new java.util.ArrayList<Component>();
        var id = UUID.nameUUIDFromBytes("EphemeraReveal".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var recipient = new ServerPlayer(world.getServer(), world, new GameProfile(id, "EphemeraReveal"),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message) {
                messages.add(message);
            }
        };
        recipient.connection = FakePlayerFactory.getMinecraft(world).connection;
        recipient.connection.markClientLoaded();
        recipient.setPos(6.5, 82, 6.5);
        world.addNewPlayer(recipient);
        recipient.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HexItems.STAFF_OAK.get()));
        var target = new EntityIota(recipient);
        check(cast(caster, "ephemera:getrevealcost", true, target).getLast().equals(new DoubleIota(0.1)),
                "each server starts with default reveal price");
        cast(caster, "ephemera:revealtoother", false, target, StringIota.makeUnchecked("x".repeat(256)));
        check(messages.isEmpty(), "oversize reveal delivers nothing");
        var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(caster, "ephemera:revealtoother", true, target, new DoubleIota(37));
        check(messages.size() == 1 && messages.getFirst().getString().contains("\"37")
                && before - battery.getMedia() == MediaConstants.DUST_UNIT / 10,
                "recipient receives one quoted value for default price");
        check(cast(caster, "ephemera:getrevealcost", true, target).getLast().equals(new DoubleIota(10)),
                "immediate repeated reveal costs ten dust");
        cast(recipient, "ephemera:clearrevealcost", false);
        check(cast(caster, "ephemera:getrevealcost", true, target).getLast().equals(new DoubleIota(10)),
                "unfunded reset preserves recipient history");
        recipient.getInventory().setItem(10, ItemMediaHolder.withMedia(new ItemStack(HexItems.BATTERY.get()),
                MediaConstants.DUST_UNIT, MediaConstants.DUST_UNIT));
        cast(recipient, "ephemera:clearrevealcost", true);
        check(cast(caster, "ephemera:getrevealcost", true, target).getLast().equals(new DoubleIota(0.1)),
                "recipient can pay to reset its own history");
        world.removePlayerImmediately(recipient, Entity.RemovalReason.DISCARDED);
    }

    private void verifyConjured(ServerLevel world, ServerPlayer caster) {
        var block = new BlockPos(8, 82, 9);
        var blue = HexItems.DYE_PIGMENTS.get(DyeColor.BLUE).get();
        if (!restoring) {
            var red = HexItems.DYE_PIGMENTS.get(DyeColor.RED).get();
            HexAPI.instance().setPigment(caster, new FrozenPigment(new ItemStack(red), caster.getUUID()));
            cast(caster, "hexcasting:conjure_block", true, pos(block));
            var original = (BlockEntityConjured) world.getBlockEntity(block);
            check(original.getColorizer().item().is(red), "actual base conjured block uses red owner pigment");
            var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
            long before = battery.getMedia();
            cast(caster, "ephemera:paintconjured", true, pos(block), new ItemTypeIota(blue));
            check(before - battery.getMedia() == MediaConstants.DUST_UNIT / 10, "paint applies owner discount");
        }
        var painted = (BlockEntityConjured) world.getBlockEntity(block);
        check(painted.getColorizer().item().is(blue) && painted.getColorizer().owner().equals(caster.getUUID()),
                "real MoreIotas type paints original base block and colorizer survives restart");
    }

    private static void verifyParticleBurst(ServerLevel world, ServerPlayer caster) {
        var position = caster.position().add(1, 1, 0);
        var direction = new Vec3(4, 0, 0);
        var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(caster, "ephemera:particleburst", false, new Vec3Iota(position), new Vec3Iota(direction),
                new DoubleIota(1), new DoubleIota(5));
        check(before == battery.getMedia(), "invalid particle spread consumes no media");
        cast(caster, "ephemera:particleburst", true, new Vec3Iota(position), new Vec3Iota(direction),
                new DoubleIota(1), new DoubleIota(0.25));
        check(before - battery.getMedia() == MediaConstants.DUST_UNIT / 100, "native burst charges functional original price");

        var pigment = HexAPI.instance().getPigment(caster);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        try {
            var payload = new ParticleBurstPayload(position, new Vec3(2, 0, 0), 1, 0.25, pigment);
            ParticleBurstPayload.STREAM_CODEC.encode(buffer, payload);
            var decoded = ParticleBurstPayload.STREAM_CODEC.decode(buffer);
            check(decoded.origin().equals(position) && decoded.direction().equals(new Vec3(2, 0, 0))
                    && decoded.positionSpread() == 1 && decoded.speedSpread() == 0.25
                    && decoded.pigment().owner().equals(pigment.owner())
                    && ItemStack.matches(decoded.pigment().item(), pigment.item())
                    && buffer.readableBytes() == 0, "registered particle payload retains exact coordinates, spreads and pigment");
        } finally {
            buffer.release();
        }
    }

    private void verifyArmor(ServerLevel world) {
        var chest = (ChestBlockEntity) world.getBlockEntity(HASH_CHEST);
        if (restoring) {
            var restored = chest.getItem(2);
            var savedStatus = ConjuredArmorItem.storedStatus(restored);
            check(restored.getItem() instanceof ConjuredArmorItem && savedStatus.effect().equals(MobEffects.SPEED)
                    && savedStatus.amplifier() == 0 && restored.getMaxDamage() - restored.getDamageValue() == 60
                    && restored.has(DataComponents.EQUIPPABLE) && restored.has(DataComponents.ATTRIBUTE_MODIFIERS),
                    "real conjured armor restores original item, effect, equipment and durability from disk");
        }

        armorWearer = player(world, "EphemeraArmor");
        var target = new EntityIota(armorWearer);
        armorWearer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        var battery = HexAPI.instance().findMediaHolder(armorWearer.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(armorWearer, "ephemera:magearmor", false, target, new DoubleIota(60), new DoubleIota(2),
                new PotionIota(MobEffects.BAD_OMEN), new DoubleIota(1));
        check(armorWearer.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && before == battery.getMedia(),
                "status blacklist rejects before armor or payment");
        cast(armorWearer, "ephemera:magearmor", true, target, new DoubleIota(60), new DoubleIota(2),
                new PotionIota(MobEffects.SPEED), new DoubleIota(1));
        var helmet = armorWearer.getItemBySlot(EquipmentSlot.HEAD);
        check(helmet.getItem() instanceof ConjuredArmorItem && helmet.getMaxDamage() - helmet.getDamageValue() == 60
                && armorWearer.getItemBySlot(EquipmentSlot.LEGS).getItem() instanceof ConjuredArmorItem
                && armorWearer.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof ConjuredArmorItem
                && armorWearer.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE)
                && before - battery.getMedia() == 15 * MediaConstants.DUST_UNIT,
                "accepted spell equips three native items, preserves existing armor and charges actual cost");
        if (!restoring) chest.setItem(2, helmet.copy());
        armorWearer.getInventory().setItem(11, helmet.copy());
        var protection = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        helmet.enchant(protection, 2);
    }

    private void verifyArmorTick(ServerLevel world) {
        var helmet = armorWearer.getItemBySlot(EquipmentSlot.HEAD);
        var enchants = EnchantmentHelper.getEnchantmentsForCrafting(helmet);
        var shame = ResourceKey.create(Registries.ENCHANTMENT, EphemeraNative.id("shame"));
        check(!helmet.isEmpty() && helmet.getMaxDamage() - helmet.getDamageValue() < 60,
                "native armor decay at game time " + world.getGameTime() + ", damage " + helmet.getDamageValue());
        var speed = armorWearer.getEffect(MobEffects.SPEED);
        check(speed != null && speed.getAmplifier() == 0, "native armor applies Speed to the wearer");
        check(enchants.keySet().size() == 1 && enchants.keySet().iterator().next().is(shame),
                "native ticks replace other enchants with only Shame");
        check(armorWearer.getInventory().getItem(11).isEmpty(), "native ticks dissolve the spare");
        world.removePlayerImmediately(armorWearer, Entity.RemovalReason.DISCARDED);
    }

    private void verifyStatus(ServerLevel world, ServerPlayer caster) {
        var effect = new PotionIota(MobEffects.SPEED);
        var chest = (ChestBlockEntity) world.getBlockEntity(HASH_CHEST);
        if (restoring) {
            var saved = HexAPI.instance().findIotaHolder(chest.getItem(1)).readIota();
            check(effect.equals(saved) && cast(caster, "ephemera:getstatuscategory", true, saved)
                    .getLast().equals(new DoubleIota(1)), "actual potion Iota from saved focus resolves native status");
            return;
        }
        var pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        var center = new Vec3(8.5, 82, 12.5);
        pig.setPos(center);
        var chicken = EntityTypes.CHICKEN.create(world, EntitySpawnReason.COMMAND);
        chicken.setPos(center.add(1.5, 0, 0));
        check(world.addFreshEntity(pig) && world.addFreshEntity(chicken), "actual creatures for status search");
        pig.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 1));
        var pigIota = new EntityIota(pig);
        var effects = (ListIota) cast(caster, "ephemera:getstatus", true, pigIota).getLast();
        check(effects.getList().size() == 1 && effects.getList().getFirst().equals(effect),
                "registered effect query creates native typed PotionIota");
        check(cast(caster, "ephemera:getstatusduration", true, pigIota, effect).getLast().equals(new DoubleIota(6)),
                "duration in seconds");
        check(cast(caster, "ephemera:getstatuslevel", true, pigIota, effect).getLast().equals(new DoubleIota(2)),
                "one indexed amplifier");
        var group = (ListIota) cast(caster, "ephemera:getbystatus", true, effect, new Vec3Iota(center), new DoubleIota(2)).getLast();
        check(group.getList().size() == 1 && ((EntityIota) group.getList().getFirst()).getEntity(world) == pig,
                "matching real effected entity");
        var inverse = (ListIota) cast(caster, "ephemera:getbystatusinverse", true, effect, new Vec3Iota(center), new DoubleIota(2)).getLast();
        check(inverse.getList().stream().anyMatch(value -> value instanceof EntityIota entity && entity.getEntity(world) == chicken)
                && inverse.getList().stream().noneMatch(value -> value instanceof EntityIota entity && entity.getEntity(world) == pig),
                "inverse query finds unaffected creature");
        var single = cast(caster, "ephemera:getbystatussingle", true, effect, new Vec3Iota(center)).getLast();
        check(single instanceof EntityIota entity && entity.getEntity(world) == pig, "single-cell status query");
        var battery = HexAPI.instance().findMediaHolder(caster.getInventory().getItem(10));
        long before = battery.getMedia();
        cast(caster, "ephemera:removestatus", true, pigIota, effect);
        check(!pig.hasEffect(MobEffects.SPEED) && before - battery.getMedia() ==
                (long) (Math.pow(2, 1.1) * 6 * MediaConstants.DUST_UNIT) / 10,
                "real status removal applies exact beneficial cost");
        cast(caster, "ephemera:getstatuslevel", false, pigIota, effect);
        check(pig.hasEffect(MobEffects.NAUSEA), "missing effect applies original nausea mishap");
        before = battery.getMedia();
        cast(caster, "ephemera:invisibility", true, pigIota, new DoubleIota(3));
        check(pig.hasEffect(MobEffects.INVISIBILITY) && pig.getEffect(MobEffects.INVISIBILITY).getDuration() == 60
                && before - battery.getMedia() == (MediaConstants.DUST_UNIT / 3) * 3,
                "registered invisibility uses the native base effect spell and original price");
        pig.addEffect(new MobEffectInstance(MobEffects.SPEED, -1, 0));
        before = battery.getMedia();
        cast(caster, "ephemera:removestatus", true, pigIota, effect);
        check(pig.hasEffect(MobEffects.SPEED) && battery.getMedia() == before,
                "infinite effect survives for zero media");
        var focus = new ItemStack(HexItems.FOCUS.get());
        check(HexAPI.instance().findIotaHolder(focus).writeIota(effect, false), "real potion focus writes");
        chest.setItem(1, focus);
    }

    private void exercise(ServerLevel world) throws Exception {
        var player = player(world, "EphemeraFixture");
        if (!restoring) {
            verifyWisp(world, player);
            cast(player, "hexal:link/others", true, pos(FIRST), pos(SECOND));
            var property = cast(player, "ephemera:getpropertyvalue", true, pos(DOOR), StringIota.makeUnchecked("HINGE")).getLast();
            check(property instanceof StringIota name && name.getString().equals("RIGHT"), "enum property yields MoreIotas StringIota");
            check(cast(player, "ephemera:getpropertyvalue", true, pos(DOOR), StringIota.makeUnchecked("unknown")).getLast()
                    instanceof NullIota, "missing block property yields null");

            var focus = new ItemStack(HexItems.FOCUS.get());
            HexAPI.instance().findIotaHolder(focus).writeIota(StringIota.makeUnchecked(NODE_NAME), false);
            var hit = new BlockHitResult(Vec3.atCenterOf(INDEX), Direction.UP, INDEX, false);
            check(world.getBlockState(INDEX).useItemOn(focus, world, player, InteractionHand.MAIN_HAND, hit).consumesAction(),
                    "actual focus writes typed index");
            for (var name : List.of("relay_index", "relay_tp_detector")) {
                var recipe = ResourceKey.create(Registries.RECIPE, EphemeraNative.id(name));
                check(world.getServer().getRecipeManager().byKey(recipe).isPresent(), name + " recipe loads");
            }
        }

        verifyHashAndFilter(world, player);
        verifyStatus(world, player);
        verifyFlight(world);
        verifyRepair(world);
        verifyThoth(player);
        verifyInspection(world, player);
        verifyFrame(world);
        verifyReveal(world, player);
        verifyConjured(world, player);
        verifyParticleBurst(world, player);
        verifyArmor(world);
        var scanned = (ListIota) cast(player, "ephemera:networkscan", true, pos(FIRST), new DoubleIota(1)).getLast();
        check(scanned.getList().size() == 2, "real two-node network traversal");
        var match = cast(player, "ephemera:networkindex", true, pos(FIRST), StringIota.makeUnchecked(NODE_NAME)).getLast();
        check(match instanceof Vec3Iota location && BlockPos.containing(location.getVec3()).equals(SECOND),
                "typed named index resolves to its real remote relay");
        check(cast(player, "ephemera:networkindex", true, pos(FIRST), StringIota.makeUnchecked("absent")).getLast()
                instanceof NullIota, "missing index returns null");

        var target = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        var start = new Vec3(5.5, 82, 7.5);
        target.setPos(start);
        check(world.addFreshEntity(target), "actual teleport target");
        var before = HexAPI.instance().findMediaHolder(player.getInventory().getItem(10)).getMedia();
        cast(player, "ephemera:networktp", false, new EntityIota(target), pos(FIRST), new Vec3Iota(new Vec3(24, 82, 5)));
        check(target.position().equals(start) && !powered(world, DETECTOR_OUT), "invalid destination leaves state unchanged");
        cast(player, "ephemera:networktp", true, new EntityIota(target), pos(FIRST), new Vec3Iota(DESTINATION));
        var after = HexAPI.instance().findMediaHolder(player.getInventory().getItem(10)).getMedia();
        check(target.position().equals(DESTINATION) && before - after == 3 * MediaConstants.SHARD_UNIT,
                "living entity teleports with its original paid cost");
        check(powered(world, DETECTOR_IN) && powered(world, DETECTOR_OUT), "both native redstone detectors pulse");
    }

    private static boolean powered(ServerLevel world, BlockPos pos) {
        return world.getBlockState(pos).getValue(BlockStateProperties.POWERED);
    }

    private void run(ServerTickEvent.Post event, int tick) {
        var dir = FMLPaths.GAMEDIR.get();
        var world = event.getServer().overworld();
        try {
            if (tick == 10) {
                exercise(world);
                return;
            }
            verifyArmorTick(world);
            check(!powered(world, DETECTOR_IN) && !powered(world, DETECTOR_OUT), "native scheduled pulse expires");
            if (!restoring) Files.writeString(dir.resolve("capture.txt"), "linked block graph and typed index");
            LOG.info(restoring ? "EPHEMERA RELAY RESTART PASS" : "EPHEMERA RELAY AND RIDER CAPTURE PASS");
            Files.writeString(dir.resolve("acceptance-result.txt"), "PASS " + Files.readString(dir.resolve("expected-token.txt")));
            event.getServer().halt(false);
        } catch (Throwable failure) {
            LOG.error("EPHEMERA ACCEPTANCE FAIL", failure);
            event.getServer().halt(false);
        }
    }
}
