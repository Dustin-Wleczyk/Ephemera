package net.beholderface.ephemera.blocks;

import at.petrak.hexcasting.api.casting.eval.env.CircleCastEnv;
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage;
import at.petrak.hexcasting.common.blocks.circles.BlockSlate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

public final class InertSlateBlock extends BlockSlate {
    public InertSlateBlock(Properties properties) { super(properties); }

    @Override public boolean canEnterFromDirection(Direction incoming, BlockPos pos, BlockState state, ServerLevel world) {
        return false;
    }

    @Override public EnumSet<Direction> possibleExitDirections(BlockPos pos, BlockState state, Level world) {
        return EnumSet.noneOf(Direction.class);
    }

    @Override public ControlFlow acceptControlFlow(CastingImage image, CircleCastEnv env, Direction incoming,
                                                    BlockPos pos, BlockState state, ServerLevel world) {
        return new ControlFlow.Stop();
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return null; }
}
