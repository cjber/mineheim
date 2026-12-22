package dev.cjber.mineheimmead;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A barrel that turns a mead base into six meads. The batch is scheduled when it is filled and
 * finishes half a day later, but only with a roof overhead: until then the check repeats.
 */
public final class FermenterBlock extends Block {
  public static final MapCodec<FermenterBlock> CODEC = simpleCodec(FermenterBlock::new);
  public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);
  public static final BooleanProperty READY = BooleanProperty.create("ready");

  public static final int FERMENT_TICKS = 12000;
  public static final int RECHECK_TICKS = 200;
  public static final int BATCH = 6;

  public FermenterBlock(Properties properties) {
    super(properties);
    registerDefaultState(stateDefinition.any().setValue(KIND, Kind.EMPTY).setValue(READY, false));
  }

  @Override
  protected MapCodec<FermenterBlock> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(KIND, READY);
  }

  /**
   * True when a block covers the fermenter, judged by the height map so it is exact at once, so a
   * batch may finish.
   */
  public static boolean roofed(Level level, BlockPos pos) {
    return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())
        > pos.getY() + 1;
  }

  @Override
  protected InteractionResult useItemOn(
      ItemStack stack,
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    Kind kind = MineheimMead.baseKind(stack);
    if (kind == null || state.getValue(KIND) != Kind.EMPTY) {
      return InteractionResult.TRY_WITH_EMPTY_HAND;
    }
    if (level instanceof ServerLevel server) {
      server.setBlock(pos, state.setValue(KIND, kind).setValue(READY, false), Block.UPDATE_ALL);
      server.scheduleTick(pos, this, FERMENT_TICKS);
      server.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 1f);
      if (!player.isCreative()) {
        stack.shrink(1);
      }
    }
    return InteractionResult.SUCCESS;
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    if (!(level instanceof ServerLevel server)) {
      return InteractionResult.SUCCESS;
    }
    Kind kind = state.getValue(KIND);
    if (kind == Kind.EMPTY) {
      tell(player, "empty");
    } else if (!state.getValue(READY)) {
      tell(player, roofed(level, pos) ? "fermenting" : "needs_roof");
    } else {
      popResource(server, pos.above(), new ItemStack(MineheimMead.mead(kind), BATCH));
      server.setBlock(
          pos, state.setValue(KIND, Kind.EMPTY).setValue(READY, false), Block.UPDATE_ALL);
      server.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1f, 1f);
    }
    return InteractionResult.SUCCESS;
  }

  private static void tell(Player player, String key) {
    if (player instanceof ServerPlayer serverPlayer) {
      serverPlayer.sendSystemMessage(Component.translatable("message.mineheim_mead." + key), true);
    }
  }

  @Override
  protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
    if (state.getValue(KIND) == Kind.EMPTY || state.getValue(READY)) {
      return;
    }
    if (roofed(level, pos)) {
      level.setBlock(pos, state.setValue(READY, true), Block.UPDATE_ALL);
      level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 1.4f);
    } else {
      level.scheduleTick(pos, this, RECHECK_TICKS);
    }
  }

  /** A broken fermenter gives back the base it was filled with, though not a finished batch. */
  @Override
  protected void affectNeighborsAfterRemoval(
      BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
    Kind kind = state.getValue(KIND);
    if (kind != Kind.EMPTY && !state.getValue(READY)) {
      // A replacement at this position would inherit the pending finish or roof check.
      level.getBlockTicks().clearArea(new BoundingBox(pos));
      popResource(level, pos, new ItemStack(MineheimMead.base(kind)));
    }
  }
}
