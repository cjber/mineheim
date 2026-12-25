package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Builds one altar, a chunk at a time, from its plan. */
public final class AltarPiece extends StructurePiece {
  /** How far a plinth reaches down where the ground falls away under the ring. */
  private static final int DEEPEST = 12;

  private final Tier tier;
  private final long seed;
  private final Rotation turn;

  AltarPiece(Tier tier, long seed, Rotation turn, BlockPos centre) {
    super(
        Altars.PIECE,
        0,
        BoundingBox.fromCorners(
            centre.offset(-AltarPlan.RADIUS, 0, -AltarPlan.RADIUS),
            centre.offset(AltarPlan.RADIUS, AltarPlan.HEIGHT, AltarPlan.RADIUS)));
    this.tier = tier;
    this.seed = seed;
    this.turn = turn;
  }

  AltarPiece(CompoundTag tag) {
    super(Altars.PIECE, tag);
    tier = tag.read("tier", Tier.CODEC).orElse(Tier.MEADOWS);
    seed = tag.getLongOr("seed", 0);
    turn = tag.read("turn", Rotation.CODEC).orElse(Rotation.NONE);
  }

  @Override
  protected void addAdditionalSaveData(
      StructurePieceSerializationContext context, CompoundTag tag) {
    tag.store("tier", Tier.CODEC, tier);
    tag.putLong("seed", seed);
    tag.store("turn", Rotation.CODEC, turn);
  }

  @Override
  public void postProcess(
      WorldGenLevel level,
      StructureManager structures,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox chunk,
      ChunkPos chunkPos,
      BlockPos reference) {
    BlockPos centre =
        new BlockPos(
            boundingBox.getCenter().getX(), boundingBox.minY(), boundingBox.getCenter().getZ());
    AltarPlan plan = AltarPlan.of(tier, seed);
    for (BlockPos ground : plan.ground()) {
      BlockPos pos = centre.offset(ground.rotate(turn));
      if (chunk.isInside(pos)) {
        clear(level, pos);
        support(level, pos.below(2), plan.footing());
      }
    }
    plan.blocks()
        .forEach((local, state) -> {
          BlockPos pos = centre.offset(new BlockPos((Vec3i) local).rotate(turn));
          if (chunk.isInside(pos)) {
            level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
          }
        });
  }

  private static void clear(WorldGenLevel level, BlockPos pos) {
    for (int up = 0; up <= AltarPlan.HEIGHT; up++) {
      level.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }

  private static void support(WorldGenLevel level, BlockPos top, BlockState footing) {
    for (int down = 0; down < DEEPEST; down++) {
      BlockPos pos = top.below(down);
      BlockState there = level.getBlockState(pos);
      if (!there.canBeReplaced() && there.getFluidState().isEmpty()) {
        return;
      }
      level.setBlock(pos, footing, Block.UPDATE_CLIENTS);
    }
  }
}
