package dev.cjber.mineheimwilds.journey;

import com.mojang.serialization.MapCodec;
import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.boss.Bosses;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The stone in the middle of an altar. The right offering on it calls the boss of its tier. */
public final class OfferingStone extends Block {
  public static final EnumProperty<Tier> TIER = EnumProperty.create("tier", Tier.class);

  /**
   * How far a boss can chase from its altar, at any height, and still keep the altar from calling
   * another.
   */
  private static final int BOSS_RANGE = 96;

  private static final MapCodec<OfferingStone> CODEC = simpleCodec(OfferingStone::new);

  // Kept to the boxes of scripts/journey_art.py.
  private static final VoxelShape SHAPE =
      Shapes.or(
          Block.box(0, 0, 0, 16, 4, 16),
          Block.box(2, 4, 2, 14, 11, 14),
          Block.box(0, 11, 0, 16, 16, 16));

  OfferingStone(BlockBehaviour.Properties properties) {
    super(properties);
    registerDefaultState(stateDefinition.any().setValue(TIER, Tier.MEADOWS));
  }

  @Override
  protected MapCodec<OfferingStone> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(TIER);
  }

  @Override
  protected VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return SHAPE;
  }

  @Override
  protected boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }

  public static Boss boss(BlockState state) {
    return Journey.boss(state.getValue(TIER));
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    if (level instanceof ServerLevel) {
      sayOffering(player, boss(state));
    }
    return InteractionResult.SUCCESS;
  }

  @Override
  protected InteractionResult useItemOn(
      ItemStack held,
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    Boss boss = boss(state);
    if (awake(level, pos, boss)) {
      if (level instanceof ServerLevel && Offering.of(boss).acceptedBy(held)) {
        player.sendOverlayMessage(Component.translatable("altar.mineheim_wilds.awake"));
      }
      // In a fight the click is meant for the shield.
      return InteractionResult.PASS;
    }
    if (held.isEmpty()) {
      return InteractionResult.TRY_WITH_EMPTY_HAND;
    }
    if (level instanceof ServerLevel server) {
      offer(server, pos, boss, player, held);
    }
    return InteractionResult.SUCCESS;
  }

  private static void offer(
      ServerLevel level, BlockPos pos, Boss boss, Player player, ItemStack held) {
    Offering offering = Offering.of(boss);
    if (!offering.acceptedBy(held)) {
      sayOffering(player, boss);
    } else if (level.getDifficulty() == Difficulty.PEACEFUL) {
      player.sendOverlayMessage(Component.translatable("altar.mineheim_wilds.peaceful"));
    } else if (Bosses.summon(level, pos, boss, player.position()) == null) {
      player.sendOverlayMessage(Component.translatable("altar.mineheim_wilds.no_room"));
    } else {
      held.consume(offering.count(), player);
      level.playSound(
          null, pos, SoundEvents.TRIAL_SPAWNER_OMINOUS_ACTIVATE, SoundSource.BLOCKS, 1, 0.7F);
      level.playSound(null, pos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1, 0.5F);
      level.sendParticles(
          ParticleTypes.TRIAL_OMEN,
          pos.getX() + 0.5,
          pos.getY() + 1.1,
          pos.getZ() + 0.5,
          30,
          0.4,
          0.1,
          0.4,
          0.02);
      level.gameEvent(player, GameEvent.BLOCK_ACTIVATE, pos);
    }
  }

  private static boolean awake(Level level, BlockPos pos, Boss boss) {
    return !level
        .getEntities(
            Bosses.type(boss),
            new AABB(pos).inflate(BOSS_RANGE, level.getHeight(), BOSS_RANGE),
            entity -> entity.isAlive())
        .isEmpty();
  }

  private static void sayOffering(Player player, Boss boss) {
    Offering offering = Offering.of(boss);
    player.sendOverlayMessage(
        Component.translatable(
            "altar.mineheim_wilds.wants", offering.count(), offering.stack().getHoverName()));
  }

  @Override
  public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
    if (random.nextInt(4) == 0) {
      level.addParticle(
          ParticleTypes.ENCHANT,
          pos.getX() + 0.5,
          pos.getY() + 1.8,
          pos.getZ() + 0.5,
          random.nextDouble() * 3 - 1.5,
          -random.nextDouble(),
          random.nextDouble() * 3 - 1.5);
    }
  }
}
