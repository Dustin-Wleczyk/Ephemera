package net.beholderface.ephemera.blocks

import at.petrak.hexcasting.api.HexAPI
import at.petrak.hexcasting.api.casting.iota.Iota
import at.petrak.hexcasting.api.casting.iota.IotaType
import at.petrak.hexcasting.api.casting.iota.NullIota
import at.petrak.hexcasting.api.casting.mishaps.MishapOthersName
import at.petrak.hexcasting.common.items.storage.ItemFocus
import at.petrak.hexcasting.common.lib.HexSounds
import net.beholderface.ephemera.EphemeraNative
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundSource
import net.minecraft.util.RandomSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext

abstract class RelayAttachment(properties: Properties) : Block(properties) {
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(BlockStateProperties.FACING)
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState =
        defaultBlockState().setValue(BlockStateProperties.FACING, context.clickedFace)

    override fun getShape(state: BlockState, world: BlockGetter, pos: BlockPos, context: CollisionContext) =
        box(4.0, 4.0, 4.0, 12.0, 12.0, 12.0)
}

class RelayTPDetectorBlock(properties: Properties) : RelayAttachment(properties) {
    init {
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.POWERED, false))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(BlockStateProperties.POWERED)
    }

    fun notifyTeleport(state: BlockState, level: ServerLevel, pos: BlockPos) {
        level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.POWERED, true))
        level.scheduleTick(pos, this, 20)
    }

    override fun tick(state: BlockState, level: ServerLevel, pos: BlockPos, random: RandomSource) {
        if (!level.blockTicks.hasScheduledTick(pos, this)) {
            level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.POWERED, false))
        }
    }

    override fun isSignalSource(state: BlockState) = true
    override fun getSignal(state: BlockState, level: BlockGetter, pos: BlockPos, dir: Direction) =
        if (state.getValue(BlockStateProperties.POWERED)) 15 else 0
    override fun getDirectSignal(state: BlockState, level: BlockGetter, pos: BlockPos, dir: Direction) =
        getSignal(state, level, pos, dir)
}

class RelayIndexBlock(properties: Properties) : RelayAttachment(properties), EntityBlock {
    override fun newBlockEntity(pos: BlockPos, state: BlockState) = RelayIndexBlockEntity(pos, state)

    override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player,
                           hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        if (stack.item !is ItemFocus) return InteractionResult.PASS
        val index = level.getBlockEntity(pos) as? RelayIndexBlockEntity ?: return InteractionResult.PASS
        if (level is ServerLevel) {
            if (!level.mayInteract(player, pos)) return InteractionResult.FAIL
            val focus = HexAPI.instance().findIotaHolder(stack) ?: return InteractionResult.PASS
            if (hand == InteractionHand.OFF_HAND) {
                if (!focus.writeIota(index.storedIota, false)) return InteractionResult.FAIL
            } else {
                val stored = focus.readIota() ?: NullIota()
                if (MishapOthersName.getTrueNameMishapFromDatum(level, stored, player) != null) return InteractionResult.FAIL
                index.store(stored)
            }
            level.playSound(null, pos, HexSounds.CAST_SPELL.value(), SoundSource.BLOCKS, 1f, 1f)
        }
        return InteractionResult.SUCCESS
    }
}

class RelayIndexBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(EphemeraNative.INDEX_ENTITY.get(), pos, state) {
    var storedIota: Iota = NullIota()
        private set

    fun store(iota: Iota) {
        storedIota = iota
        setChanged()
    }

    override fun loadAdditional(input: ValueInput) {
        super.loadAdditional(input)
        storedIota = input.read("StoredIota", IotaType.TYPED_CODEC).orElseGet(::NullIota)
    }

    override fun saveAdditional(output: ValueOutput) {
        super.saveAdditional(output)
        output.store("StoredIota", IotaType.TYPED_CODEC, storedIota)
    }
}
