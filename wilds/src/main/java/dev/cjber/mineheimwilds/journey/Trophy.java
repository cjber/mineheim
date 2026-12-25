package dev.cjber.mineheimwilds.journey;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Tier;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A boss's head on a wall. Using it takes the power of that boss. */
public final class Trophy extends HorizontalDirectionalBlock {
  private static final MapCodec<Trophy> CODEC =
      RecordCodecBuilder.mapCodec(instance ->
          instance
              .group(
                  Tier.CODEC.fieldOf("tier").forGetter(trophy -> trophy.boss.tier()),
                  propertiesCodec())
              .apply(instance, (tier, properties) -> new Trophy(Journey.boss(tier), properties)));

  private static final Map<Direction, VoxelShape> SHAPES =
      Shapes.rotateHorizontal(Block.box(2, 2, 6, 14, 14, 16));

  private final Boss boss;

  Trophy(Boss boss, BlockBehaviour.Properties properties) {
    super(properties);
    this.boss = boss;
    registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
  }

  public Boss boss() {
    return boss;
  }

  @Override
  protected MapCodec<Trophy> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING);
  }

  @Override
  protected VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return SHAPES.get(state.getValue(FACING));
  }

  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {
    for (Direction direction : context.getNearestLookingDirections()) {
      if (direction.getAxis().isHorizontal()) {
        BlockState state = defaultBlockState().setValue(FACING, direction.getOpposite());
        if (state.canSurvive(context.getLevel(), context.getClickedPos())) {
          return state;
        }
      }
    }
    return null;
  }

  @Override
  protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
    Direction facing = state.getValue(FACING);
    BlockPos wall = pos.relative(facing.getOpposite());
    return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
  }

  @Override
  protected BlockState updateShape(
      BlockState state,
      LevelReader level,
      ScheduledTickAccess ticks,
      BlockPos pos,
      Direction direction,
      BlockPos neighbourPos,
      BlockState neighbour,
      RandomSource random) {
    return direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
        ? Blocks.AIR.defaultBlockState()
        : state;
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    if (player instanceof ServerPlayer taker) {
      Powers.take(taker, boss);
    }
    return InteractionResult.SUCCESS;
  }
}
