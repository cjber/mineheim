package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.mixin.ServerLevelAccessor;
import dev.cjber.mineheimwilds.mixin.StructureCheckAccessor;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import java.util.Comparator;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Finds the nearest altar of a tier. It works out where altars generate from the world's noise on a
 * worker thread, as the game does for new chunks, so no chunk is loaded and the server never waits.
 */
final class AltarSearch {
  /** How far to look, in blocks. The rarest land, swamp, can be some 8000 blocks away. */
  private static final int RANGE = 10_000;

  /** How far a player has to travel, in blocks, before a search that found nothing is repeated. */
  private static final int SAME_LAND = 500;

  record Altar(ChunkPos start, BlockPos pos) {}

  private final ServerLevel level;
  private final Structure structure;
  private final RandomSpreadStructurePlacement placement;
  private final Tier tier;
  private final BlockPos from;

  /** Altars already worked out but not yet returned, nearest first. */
  private final PriorityQueue<Altar> found =
      new PriorityQueue<>(Comparator.comparingDouble(altar -> distance(altar.pos())));

  private int ring;
  private CompletableFuture<Optional<BlockPos>> result;
  private volatile boolean stopped;

  AltarSearch(ServerLevel level, Tier tier, BlockPos from) {
    this.level = level;
    this.tier = tier;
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

  /** Completes on the server thread, or on any thread if it fails. */
  CompletableFuture<Optional<BlockPos>> run() {
    result = search();
    return result;
  }

  void stop() {
    stopped = true;
  }

  /** Whether it is over and there was no altar in range. */
  boolean foundNothing() {
    return result.state() == Future.State.SUCCESS && result.resultNow().isEmpty();
  }

  /** Whether a search from here would look over much the same land for the same altars. */
  boolean covers(Tier tier, BlockPos pos) {
    return tier == this.tier && distance(pos) <= SAME_LAND * SAME_LAND;
  }

  private CompletableFuture<Optional<BlockPos>> search() {
    MinecraftServer server = level.getServer();
    return CompletableFuture.supplyAsync(this::next, Util.backgroundExecutor())
        .thenComposeAsync(
            altar ->
                altar.isEmpty() || generates(altar.get())
                    ? CompletableFuture.completedFuture(altar.map(Altar::pos))
                    : search(),
            // Behind what the server already has queued, such as what a chunk just made holds.
            // Handed straight to the server, a search that is over at once would jump that queue.
            task -> server.schedule(new TickTask(server.getTickCount(), task)));
  }

  /** False where the land was made before altars were, or without structures. */
  boolean generates(Altar altar) {
    StructureCheck check = ((ServerLevelAccessor) level).mineheimWilds$structureCheck();
    // Left to itself the check works the place out again, which can hold the server up for long.
    ((StructureCheckAccessor) check)
        .mineheimWilds$featureChecks()
        .computeIfAbsent(structure, key -> new Long2BooleanOpenHashMap())
        .put(altar.start().pack(), true);
    return check.checkStart(altar.start(), structure, placement, false)
        != StructureCheckResult.START_NOT_PRESENT;
  }

  /**
   * The next altar by distance. It carries on from the last one, so no land is worked out twice.
   */
  Optional<Altar> next() {
    int cell = placement.spacing() * 16;
    while (ring * cell <= RANGE) {
      // Nothing in the rings still to come can be nearer than this.
      double safe = (ring - 1) * cell - AltarStructure.SEARCH;
      if (!found.isEmpty() && safe > 0 && distance(found.peek().pos()) <= safe * safe) {
        break;
      }
      scan(ring++);
    }
    return Optional.ofNullable(found.poll());
  }

  private void scan(int ring) {
    ChunkPos middle = ChunkPos.containing(from);
    for (int x = -ring; x <= ring; x++) {
      int step = Math.abs(x) == ring || ring == 0 ? 1 : 2 * ring;
      for (int z = -ring; z <= ring; z += step) {
        if (stopped) {
          throw new CancellationException();
        }
        ChunkPos start =
            placement.getPotentialStructureChunk(
                level.getSeed(),
                middle.x() + x * placement.spacing(),
                middle.z() + z * placement.spacing());
        altarFrom(start).ifPresent(pos -> found.add(new Altar(start, pos)));
      }
    }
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
