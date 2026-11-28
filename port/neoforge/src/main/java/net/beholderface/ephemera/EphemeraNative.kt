package net.beholderface.ephemera

import net.beholderface.ephemera.blocks.InertSlateBlock
import java.util.function.Supplier
import at.petrak.hexcasting.api.HexRegistries
import at.petrak.hexcasting.api.casting.ActionRegistryEntry
import at.petrak.hexcasting.api.casting.castables.Action
import at.petrak.hexcasting.api.casting.math.HexDir
import at.petrak.hexcasting.api.casting.math.HexPattern
import at.petrak.hexcasting.api.misc.MediaConstants
import at.petrak.hexcasting.common.casting.actions.spells.OpPotionEffect
import at.petrak.hexcasting.common.lib.HexBlocks
import net.beholderface.ephemera.blocks.RelayIndexBlock
import net.beholderface.ephemera.blocks.RelayIndexBlockEntity
import net.beholderface.ephemera.blocks.RelayTPDetectorBlock
import net.beholderface.ephemera.casting.OpCancelFlight
import net.beholderface.ephemera.casting.OpClearRevealCost
import net.beholderface.ephemera.casting.OpCollisionProbe
import net.beholderface.ephemera.casting.OpDismount
import net.beholderface.ephemera.casting.OpFilteredEntityRaycast
import net.beholderface.ephemera.casting.OpFlightQuery
import net.beholderface.ephemera.casting.OpGaussianRandom
import net.beholderface.ephemera.casting.OpGetAbsorption
import net.beholderface.ephemera.casting.OpGetEffectCategory
import net.beholderface.ephemera.casting.OpGetEffects
import net.beholderface.ephemera.casting.OpGetEntitiesByStatus
import net.beholderface.ephemera.casting.OpGetMount
import net.beholderface.ephemera.casting.OpGetProperties
import net.beholderface.ephemera.casting.OpGetPropertyValue
import net.beholderface.ephemera.casting.OpGetRevealCost
import net.beholderface.ephemera.casting.OpGetRider
import net.beholderface.ephemera.casting.OpGetStatusDetail
import net.beholderface.ephemera.casting.OpHandDurability
import net.beholderface.ephemera.casting.OpHash
import net.beholderface.ephemera.casting.OpHashBits
import net.beholderface.ephemera.casting.OpIotaSize
import net.beholderface.ephemera.casting.OpNetworkScan
import net.beholderface.ephemera.casting.OpNetworkTeleport
import net.beholderface.ephemera.casting.OpNo
import net.beholderface.ephemera.casting.OpNodeIndex
import net.beholderface.ephemera.casting.OpPaintConjured
import net.beholderface.ephemera.casting.OpParticleBurst
import net.beholderface.ephemera.casting.OpMageArmor
import net.beholderface.ephemera.items.ConjuredArmorItem
import net.minecraft.world.entity.EquipmentSlot
import net.beholderface.ephemera.networking.ParticleBurstPayload
import net.beholderface.ephemera.casting.OpReadFrameRotation
import net.beholderface.ephemera.casting.OpRemoveStatus
import net.beholderface.ephemera.casting.OpRepair
import net.beholderface.ephemera.casting.OpRevealToOther
import net.beholderface.ephemera.casting.OpRideWisp
import net.beholderface.ephemera.casting.OpSetFrameRotation
import net.beholderface.ephemera.casting.OpStackSizeDeep
import net.beholderface.ephemera.casting.OpThoth
import net.beholderface.ephemera.casting.iotatypes.HashIota
import net.beholderface.ephemera.casting.iotatypes.MissingEffect
import net.beholderface.ephemera.casting.iotatypes.PotionIota
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
import net.neoforged.neoforge.registries.DeferredRegister

@Mod(EphemeraNative.ID)
class EphemeraNative(bus: IEventBus) {
    init {
        WispRiding.register()
        blocks.register(bus)
        items.register(bus)
        blockEntities.register(bus)
        effects.register(bus)
        val types = DeferredRegister.create(HexRegistries.IOTA_TYPE, ID)
        types.register("hash") { -> HashIota.TYPE }
        types.register("potion") { -> PotionIota.TYPE }
        types.register(bus)
        val actions = DeferredRegister.create(HexRegistries.ACTION, ID)
        fun register(id: String, angles: String, dir: HexDir, action: Action) {
            actions.register(id) { -> ActionRegistryEntry(HexPattern.fromAngleString(angles, dir), action) }
        }
        register("getrider", "eqqaqqwaaw", HexDir.NORTH_EAST, OpGetRider)
        register("getmount", "eeedeewaaw", HexDir.NORTH_EAST, OpGetMount)
        register("ridewisp", "aqadqqdaqa", HexDir.NORTH_WEST, OpRideWisp)
        register("dismount", "awqqaee", HexDir.SOUTH_WEST, OpDismount)
        register("networkscan", "eqqqqqaweqaeaq", HexDir.EAST, OpNetworkScan)
        register("getpropertyvalue", "qaqqqqqdwawqwaw", HexDir.EAST, OpGetPropertyValue)
        register("networkindex", "eqqqqqaweqaeaqa", HexDir.EAST, OpNodeIndex)
        register("networktp", "qqqqqwdeddwdawqqqwaq", HexDir.NORTH_WEST, OpNetworkTeleport)
        register("getproperties", "qaqqqqqwwdwewdw", HexDir.EAST, OpGetProperties)
        register("filteredentityraycast", "wqded", HexDir.EAST, OpFilteredEntityRaycast)
        register("hash", "qqawqaqw", HexDir.SOUTH_EAST, OpHash)
        register("hashbits", "eedwedew", HexDir.SOUTH_WEST, OpHashBits)
        register("getstatus", "qqqqqedwd", HexDir.SOUTH_WEST, OpGetEffects)
        register("getstatuscategory", "eeeeeqawa", HexDir.SOUTH_EAST, OpGetEffectCategory)
        register("getstatusduration", "qqqqqedwdwd", HexDir.SOUTH_WEST, OpGetStatusDetail(false))
        register("getstatuslevel", "eeeeeqawawa", HexDir.SOUTH_EAST, OpGetStatusDetail(true))
        register("getbystatus", "ewqqqqqwe", HexDir.EAST, OpGetEntitiesByStatus(false))
        register("getbystatusinverse", "qweeeeewq", HexDir.EAST, OpGetEntitiesByStatus(true))
        register("getbystatussingle", "eaeeeeeae", HexDir.EAST, OpGetEntitiesByStatus(false, true))
        register("getabsorption", "wqeawaqddaqw", HexDir.NORTH_EAST, OpGetAbsorption)
        register("removestatus", "eeeeedaqdewed", HexDir.SOUTH_WEST, OpRemoveStatus)
        register("getflight/type", "dwdwdewqded", HexDir.NORTH_EAST, OpFlightQuery(false))
        register("getflight/remaining", "dwdwdewqdedd", HexDir.NORTH_EAST, OpFlightQuery(true))
        register("cancelflight", "awawaawe", HexDir.SOUTH_WEST, OpCancelFlight)
        register("invisibility", "qqqqqaewawaweqa", HexDir.SOUTH_WEST,
            OpPotionEffect(MobEffects.INVISIBILITY, MediaConstants.DUST_UNIT / 3, false, false))
        register("repair", "waqdqqwqqdqawwqqqqqaqedeq", HexDir.WEST, OpRepair)
        register("thothcount", "wqaqwadad", HexDir.NORTH_EAST, OpThoth(false))
        register("thothyoink", "qaeaqdadad", HexDir.NORTH_WEST, OpThoth(true))
        register("gaussianrand", "eeeeq", HexDir.NORTH_EAST, OpGaussianRandom)
        register("getiotasize", "qwaeawqaqdedd", HexDir.NORTH_WEST, OpIotaSize)
        register("getstacksizedeep", "qwaeawqaqded", HexDir.NORTH_WEST, OpStackSizeDeep)
        register("getdurabilitymainhand", "qwdea", HexDir.EAST, OpHandDurability(true))
        register("getdurabilityoffhand", "aedwq", HexDir.EAST, OpHandDurability(false))
        register("collisionprobe", "qaqqqqqdaqa", HexDir.NORTH_WEST, OpCollisionProbe)
        register("readframerotation", "wwawwqwwawwaeae", HexDir.SOUTH_WEST, OpReadFrameRotation)
        register("setframerotation", "wwawwqwwawwaqdq", HexDir.SOUTH_WEST, OpSetFrameRotation)
        register("no", "wwaedadqdqdqdade", HexDir.NORTH_EAST, OpNo)
        register("getrevealcost", "qdeaaqqqqq", HexDir.EAST, OpGetRevealCost)
        register("revealtoother", "qde", HexDir.EAST, OpRevealToOther)
        register("clearrevealcost", "qdeqa", HexDir.EAST, OpClearRevealCost)
        register("paintconjured", "eqdweeqdwweeqddqdwwwdeww", HexDir.WEST, OpPaintConjured)
        register("particleburst", "deeeewaaddwqqqqa", HexDir.EAST, OpParticleBurst)
        register("magearmor", "qaweqqwqqewaqeqqqqqad", HexDir.NORTH_WEST, OpMageArmor)
        actions.register(bus)
        bus.addListener { event: RegisterPayloadHandlersEvent ->
            event.registrar("1").playToClient(ParticleBurstPayload.TYPE, ParticleBurstPayload.STREAM_CODEC) { payload, _ ->
                payload.handleClient()
            }
        }
    }

    companion object {
        const val ID = "ephemera"
        @JvmStatic fun id(path: String) = Identifier.fromNamespaceAndPath(ID, path)

        private val blocks = DeferredRegister.createBlocks(ID)
        private val items = DeferredRegister.createItems(ID)
        private val effects = DeferredRegister.create(Registries.MOB_EFFECT, ID)
        @get:JvmName("getConjuredArmor\$ephemera")
        internal val conjuredArmor = mapOf(
            EquipmentSlot.HEAD to items.registerItem("media_helmet") { ConjuredArmorItem(it, EquipmentSlot.HEAD) },
            EquipmentSlot.CHEST to items.registerItem("media_chestplate") { ConjuredArmorItem(it, EquipmentSlot.CHEST) },
            EquipmentSlot.LEGS to items.registerItem("media_leggings") { ConjuredArmorItem(it, EquipmentSlot.LEGS) },
            EquipmentSlot.FEET to items.registerItem("media_boots") { ConjuredArmorItem(it, EquipmentSlot.FEET) }
        )
        val MISSING_EFFECT = effects.register("missing", ::MissingEffect)
        private val blockEntities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID)
        private fun relayProperties(path: String) = BlockBehaviour.Properties.ofLegacyCopy(HexBlocks.SLATE_BLOCK.get())
            .setId(ResourceKey.create(Registries.BLOCK, id(path)))

        @JvmField
        val INERT_SLATE = blocks.registerBlock("fakeslate", ::InertSlateBlock,
            Supplier { BlockBehaviour.Properties.ofFullCopy(HexBlocks.SLATE.get()) })
        private val inertSlateItem = items.registerSimpleBlockItem("fakeslate", INERT_SLATE)

        val DETECTOR = blocks.register("relay_tp_detector") { -> RelayTPDetectorBlock(relayProperties("relay_tp_detector")) }
        val INDEX = blocks.register("relay_index") { -> RelayIndexBlock(relayProperties("relay_index")) }
        val INDEX_ENTITY = blockEntities.register("relay_index_entity") { ->
            BlockEntityType(BlockEntityType.BlockEntitySupplier(::RelayIndexBlockEntity), INDEX.get())
        }

        init {
            items.registerSimpleBlockItem(DETECTOR)
            items.registerSimpleBlockItem(INDEX)
        }
    }
}
