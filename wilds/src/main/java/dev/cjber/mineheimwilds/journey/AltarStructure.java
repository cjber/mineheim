package dev.cjber.mineheimwilds.journey;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.Tier;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** Finds level, dry ground of the altar's tier near the chunk the placement chose. */
public final class AltarStructure extends Structure {
  static final MapCodec<AltarStructure> CODEC =
      RecordCodecBuilder.mapCodec(instance ->
          instance
              .group(
                  settingsCodec(instance),
                  Tier.CODEC.fieldOf("tier").forGetter(structure -> structure.tier))
              .apply(instance, AltarStructure::new));

  /** Islands are small, so one placement looks over this many blocks each way for a good spot. */
  static final int SEARCH = 64;

  private static final int STEP = 16;

  /** A height difference across the ring that needs no digging in. */
  private static final int LEVEL = 2;

  /** The most the ground may drop across the ring. More would leave a cliff or a tall plinth. */
  private static final int STEEPEST = 6;

  private final Tier tier;

  private AltarStructure(StructureSettings settings, Tier tier) {
    super(settings);
    this.tier = tier;
  }

  private record Site(BlockPos pos, int slope) {}

  @Override
  protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
    int middleX = context.chunkPos().getMiddleBlockX();
    int middleZ = context.chunkPos().getMiddleBlockZ();
    Site best = null;
    for (BlockPos offset :
        BlockPos.withinManhattan(BlockPos.ZERO, SEARCH / STEP, 0, SEARCH / STEP)) {
      Site site = site(context, middleX + offset.getX() * STEP, middleZ + offset.getZ() * STEP);
      if (site != null && (best == null || site.slope < best.slope)) {
        best = site;
        if (best.slope <= LEVEL) {
          break;
        }
      }
    }
    if (best == null) {
      return Optional.empty();
    }
    BlockPos centre = best.pos;
    long seed = context.random().nextLong();
    Rotation rotation = Rotation.getRandom(context.random());
    return Optional.of(
        new GenerationStub(
            centre, builder -> builder.addPiece(new AltarPiece(tier, seed, rotation, centre))));
  }

  private static Site site(GenerationContext context, int x, int z) {
    // The biome is cheap to ask for and rules out most places before any height is worked out.
    if (!rightBiome(context, x, context.chunkGenerator().getSeaLevel() + STEP, z)) {
      return null;
    }
    int lowest = Integer.MAX_VALUE;
    int highest = Integer.MIN_VALUE;
    int total = 0;
    int[][] spots = {{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    for (int[] spot : spots) {
      int spotX = x + spot[0] * AltarPlan.RADIUS;
      int spotZ = z + spot[1] * AltarPlan.RADIUS;
      int height =
          context
              .chunkGenerator()
              .getFirstFreeHeight(
                  spotX,
                  spotZ,
                  Heightmap.Types.OCEAN_FLOOR_WG,
                  context.heightAccessor(),
                  context.randomState());
      lowest = Math.min(lowest, height);
      highest = Math.max(highest, height);
      total += height;
      if (lowest < context.chunkGenerator().getSeaLevel()
          || highest - lowest > STEEPEST
          || !rightBiome(context, spotX, height, spotZ)) {
        return null;
      }
    }
    BlockPos pos = new BlockPos(x, Math.round((float) total / spots.length), z);
    return new Site(pos, highest - lowest);
  }

  private static boolean rightBiome(GenerationContext context, int x, int y, int z) {
    return context
        .validBiome()
        .test(
            context
                .biomeSource()
                .getNoiseBiome(
                    QuartPos.fromBlock(x),
                    QuartPos.fromBlock(y),
                    QuartPos.fromBlock(z),
                    context.randomState().sampler()));
  }

  @Override
  public StructureType<?> type() {
    return Altars.STRUCTURE;
  }
}
