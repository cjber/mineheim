package dev.cjber.mineheimsmithy;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A stone hearth with an anvil on it, where items are repaired and upgraded. */
public final class ForgeBlock extends HorizontalDirectionalBlock {
  private static final MapCodec<ForgeBlock> CODEC = simpleCodec(ForgeBlock::new);
  private static final Component TITLE = Component.translatable("container.mineheim_smithy.forge");

  // Kept to the boxes of scripts/smithy_art.py.
  private static final Map<Direction, VoxelShape> SHAPES =
      Shapes.rotateHorizontal(
          Shapes.or(
              Block.box(0, 0, 0, 16, 9, 16),
              Block.box(0, 9, 12, 16, 16, 16),
              Block.box(1, 9, 2, 6, 15, 11)));

  /** The middle of the coals, from the block's centre and seen from the north. */
  private static final Vec3 COALS = new Vec3(0.2, 0.15, -0.1);

  ForgeBlock(BlockBehaviour.Properties properties) {
    super(properties);
    registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
  }

  @Override
  protected MapCodec<ForgeBlock> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING);
  }

  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {
    return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
  }

  @Override
  protected VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return SHAPES.get(state.getValue(FACING));
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    if (!level.isClientSide()) {
      player.openMenu(state.getMenuProvider(level, pos));
    }
    return InteractionResult.SUCCESS;
  }

  @Override
  protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
    return new SimpleMenuProvider(
        (containerId, inventory, player) ->
            new ForgeMenu(containerId, inventory, ContainerLevelAccess.create(level, pos)),
        TITLE);
  }

  @Override
  protected boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }

  @Override
  public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
    if (random.nextInt(3) != 0) {
      return;
    }
    Vec3 coals =
        COALS
            .add((random.nextDouble() - 0.5) * 0.4, 0, (random.nextDouble() - 0.5) * 0.4)
            .yRot((180 - state.getValue(FACING).toYRot()) * (float) (Math.PI / 180))
            .add(pos.getCenter());
    level.addParticle(ParticleTypes.SMOKE, coals.x, coals.y, coals.z, 0, 0.01, 0);
    level.addParticle(ParticleTypes.SMALL_FLAME, coals.x, coals.y, coals.z, 0, 0.01, 0);
    if (random.nextInt(8) == 0) {
      level.playLocalSound(pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.6F, 1, false);
    }
  }
}
