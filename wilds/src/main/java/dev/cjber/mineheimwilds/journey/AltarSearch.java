package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Finds the nearest altar of a tier. It works out where altars generate from the world's noise on a
 * worker thread, as the game does for new chunks, so no chunk is loaded and the server never waits.
 */
public final class AltarSearch {
  /** How far to look, in blocks. The rarest land, swamp, can be some 8000 blocks away. */
  private static final int RANGE = 10_000;

  private record Altar(ChunkPos start, BlockPos pos) {}

  private final ServerLevel level;
  private final Structure structure;
  private final RandomSpreadStructurePlacement placement;
  private final BlockPos from;

  private AltarSearch(ServerLevel level, Tier tier, BlockPos from) {
    this.level = level;
    this.from = from;
    this.structure =
        level
            .registryAccess()
            .lookupOrThrow(Registries.STRUCTURE)
            .getValueOrThrow(Altars.structure(tier));
    this.placement =
        (RandomSpreadStructurePlacement)
            level
                .registryAccess()
                .lookupOrThrow(Registries.STRUCTURE_SET)
                .getValueOrThrow(Altars.structureSet(tier))
                .placement();
  }

  /** The lowest tier whose boss still stands, or empty once all are defeated. */
  static Optional<Tier> next(Progress progress) {
    return Stream.of(Tier.values()).filter(tier -> !progress.defeated(tier)).findFirst();
  }

  /** Completes on the server thread. */
  static CompletableFuture<Optional<BlockPos>> nearest(
      ServerLevel level, Tier tier, BlockPos from) {
    return new AltarSearch(level, tier, from).search(new HashSet<>());
  }

  private CompletableFuture<Optional<BlockPos>> search(Set<ChunkPos> absent) {
    return CompletableFuture.supplyAsync(
            () -> nearestBut(Set.copyOf(absent)), Util.backgroundExecutor())
        .thenComposeAsync(
            found -> {
              if (found.isEmpty() || generates(found.get())) {
                return CompletableFuture.completedFuture(found.map(Altar::pos));
              }
              absent.add(found.get().start());
              return search(absent);
            },
            level.getServer());
  }

  /** False where the land was made before altars were, or without structures. */
  private boolean generates(Altar altar) {
    return level
            .structureManager()
            .checkStructurePresence(altar.start(), structure, placement, false)
        != StructureCheckResult.START_NOT_PRESENT;
  }

  private Optional<Altar> nearestBut(Set<ChunkPos> absent) {
    ChunkPos middle = ChunkPos.containing(from);
    int cell = placement.spacing() * 16;
    Altar best = null;
    for (int ring = 0; ring * cell <= RANGE; ring++) {
      for (int x = -ring; x <= ring; x++) {
        int step = Math.abs(x) == ring || ring == 0 ? 1 : 2 * ring;
        for (int z = -ring; z <= ring; z += step) {
          ChunkPos start =
              placement.getPotentialStructureChunk(
                  level.getSeed(),
                  middle.x() + x * placement.spacing(),
                  middle.z() + z * placement.spacing());
          if (absent.contains(start)) {
            continue;
          }
          Optional<BlockPos> pos = altarFrom(start);
          if (pos.isPresent() && (best == null || distance(pos.get()) < distance(best.pos()))) {
            best = new Altar(start, pos.get());
          }
        }
      }
      // Nothing in the rings still to come can be nearer than this.
      double safe = ring * cell - AltarStructure.SEARCH;
      if (best != null && safe > 0 && distance(best.pos()) <= safe * safe) {
        break;
      }
    }
    return Optional.ofNullable(best);
  }

  private double distance(BlockPos pos) {
    double x = pos.getX() - from.getX();
    double z = pos.getZ() - from.getZ();
    return x * x + z * z;
  }

  private Optional<BlockPos> altarFrom(ChunkPos start) {
    var chunks = level.getChunkSource();
    if (!placement.isStructureChunk(chunks.getGeneratorState(), start.x(), start.z())) {
      return Optional.empty();
    }
    return structure
        .findValidGenerationPoint(
            new Structure.GenerationContext(
                level.registryAccess(),
                chunks.getGenerator(),
                chunks.getGenerator().getBiomeSource(),
                chunks.randomState(),
                level.getStructureManager(),
                level.getSeed(),
                start,
                level,
                structure.biomes()::contains))
        .map(Structure.GenerationStub::position);
  }
}
