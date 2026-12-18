package dev.cjber.mineheimislands;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Finds spawn on a Meadows island: land whose every column on a {@link #STEP}-block grid is a spawn
 * biome, river or shore, with no other tier's biome within {@link #CLEAR_RADIUS} blocks, so a new
 * world starts in the first tier and every later tier lies across the sea.
 */
public final class IslandSpawn {
  public static final TagKey<Biome> SPAWN_BIOMES =
      TagKey.create(
          net.minecraft.core.registries.Registries.BIOME,
          Identifier.fromNamespaceAndPath("mineheim_islands", "spawn_biomes"));

  /** Grid spacing for spawn candidates and the island flood fill. */
  private static final int STEP = 64;

  /** Grid cells searched around the origin before falling back to the vanilla spawn. */
  private static final int MAX_RADIUS = 64;

  /** Islands larger than this many grid cells are treated as continents and skipped. */
  private static final int MAX_ISLAND_CELLS = 1024;

  /** How far around the spawn every biome, land or sea, must belong to the spawn tier. */
  private static final int CLEAR_RADIUS = 384;

  private static final int CLEAR_STEP = 128;

  private IslandSpawn() {}

  public static BlockPos find(ServerLevel level, NoiseBasedChunkGenerator generator) {
    return find(level, generator, level.getChunkSource().randomState());
  }

  public static BlockPos find(
      ServerLevel level, NoiseBasedChunkGenerator generator, RandomState random) {
    Search search = new Search(level, generator, random);
    for (int radius = 0; radius <= MAX_RADIUS; radius++) {
      for (int i = -radius; i <= radius; i++) {
        for (int j = -radius; j <= radius; j++) {
          if (Math.max(Math.abs(i), Math.abs(j)) != radius || search.rejected.contains(key(i, j))) {
            continue;
          }
          if (search.land(i, j)
              && search.biome(i, j).is(SPAWN_BIOMES)
              && search.clearAround(i, j)
              && search.spawnIsland(i, j)) {
            return new BlockPos(i * STEP + 8, search.height(i, j), j * STEP + 8);
          }
        }
      }
    }
    return null;
  }

  private static boolean spawnLand(Holder<Biome> biome) {
    return biome.is(SPAWN_BIOMES) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER);
  }

  private static long key(int i, int j) {
    return ((long) i << 32) | (j & 0xffffffffL);
  }

  /** One spawn search, caching surface heights by grid cell since islands share their cells. */
  private static final class Search {
    private final ServerLevel level;
    private final NoiseBasedChunkGenerator generator;
    private final RandomState random;
    private final BiomeSource biomes;
    private final Map<Long, Integer> heights = new HashMap<>();
    private final Set<Long> rejected = new HashSet<>();

    Search(ServerLevel level, NoiseBasedChunkGenerator generator, RandomState random) {
      this.level = level;
      this.generator = generator;
      this.random = random;
      this.biomes = generator.getBiomeSource();
    }

    int height(int i, int j) {
      return heights.computeIfAbsent(
          key(i, j),
          k ->
              generator.getBaseHeight(
                  i * STEP + 8, j * STEP + 8, Heightmap.Types.WORLD_SURFACE_WG, level, random));
    }

    boolean land(int i, int j) {
      return height(i, j) > generator.getSeaLevel();
    }

    /** The biome at the surface, or just above the water over sea and rivers. */
    Holder<Biome> biome(int i, int j) {
      return sample(
          i * STEP + 8, Math.max(height(i, j), generator.getSeaLevel() + 1), j * STEP + 8);
    }

    /** True when every sampled column around the cell is spawn-tier land, sea or river. */
    boolean clearAround(int i, int j) {
      int y = generator.getSeaLevel() + 1;
      for (int ox = -CLEAR_RADIUS; ox <= CLEAR_RADIUS; ox += CLEAR_STEP) {
        for (int oz = -CLEAR_RADIUS; oz <= CLEAR_RADIUS; oz += CLEAR_STEP) {
          if (!spawnLand(sample(i * STEP + 8 + ox, y, j * STEP + 8 + oz))) {
            return false;
          }
        }
      }
      return true;
    }

    /**
     * Flood fills the land around cell {@code (i, j)}, across rivers, and reports whether all of it
     * is spawn land. A failed island's cells are rejected so later candidates on it are skipped.
     */
    boolean spawnIsland(int i, int j) {
      Set<Long> island = new HashSet<>();
      ArrayDeque<int[]> queue = new ArrayDeque<>();
      island.add(key(i, j));
      queue.add(new int[] {i, j});
      while (!queue.isEmpty()) {
        int[] at = queue.poll();
        if (island.size() > MAX_ISLAND_CELLS || !spawnLand(biome(at[0], at[1]))) {
          rejected.addAll(island);
          return false;
        }
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
          int ni = at[0] + d[0];
          int nj = at[1] + d[1];
          if (!island.contains(key(ni, nj))
              && (land(ni, nj) || biome(ni, nj).is(BiomeTags.IS_RIVER))) {
            island.add(key(ni, nj));
            queue.add(new int[] {ni, nj});
          }
        }
      }
      return true;
    }

    private Holder<Biome> sample(int x, int y, int z) {
      return biomes.getNoiseBiome(
          QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler());
    }
  }
}
