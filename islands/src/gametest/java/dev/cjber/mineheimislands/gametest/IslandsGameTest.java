package dev.cjber.mineheimislands.gametest;

import dev.cjber.mineheimislands.IslandSpawn;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Checks the default island generation: spawn on Meadows land and open sea to every later tier. */
public final class IslandsGameTest {
  private static final ResourceKey<Level> ISLANDS =
      ResourceKey.create(
          Registries.DIMENSION,
          Identifier.fromNamespaceAndPath("mineheim_islands_test", "islands"));

  private static final long[] SPAWN_SEEDS = {0L, 1L, 2L, 3L, 4L, 5L};
  private static final int GRID_STEP = 64;
  private static final int GRID_RADIUS = 2048;
  private static final int MIN_OPEN_SEA = 64;

  @GameTest(maxTicks = 2400)
  public void spawnIsOnMeadowsLand(GameTestHelper test) {
    ServerLevel level = islandsLevel(test);
    NoiseBasedChunkGenerator generator = generator(level);
    test.assertTrue(
        WorldPresets.getNormalOverworld(level.registryAccess()).generator()
                instanceof NoiseBasedChunkGenerator normal
            && normal.generatorSettings().is(NoiseGeneratorSettings.OVERWORLD),
        "the normal world preset does not use the overworld noise settings");
    for (long seed : SPAWN_SEEDS) {
      RandomState random = random(level, generator, seed);
      BlockPos spawn = IslandSpawn.find(level, generator, random);
      test.assertTrue(spawn != null, "no spawn found on seed " + seed);
      int height = height(generator, level, random, spawn.getX(), spawn.getZ());
      test.assertTrue(
          height > generator.getSeaLevel(),
          "seed "
              + seed
              + " spawn "
              + spawn.toShortString()
              + " is not on land (height "
              + height
              + ")");
      Identifier biome =
          biome(generator.getBiomeSource(), random, spawn.getX(), height, spawn.getZ());
      test.assertTrue(
          Tiers.MEADOWS.equals(Tiers.TIER_OF.get(biome.toString())),
          "seed " + seed + " spawn biome is " + biome + ", not a Meadows biome");
    }
    test.succeed();
  }

  /** Snow would freeze a new player on the first night, and an islet can lack animals. */
  @GameTest(maxTicks = 3600)
  public void spawnIslandIsWarmAndWide(GameTestHelper test) {
    ServerLevel level = islandsLevel(test);
    NoiseBasedChunkGenerator generator = generator(level);
    for (long seed = 0; seed < 16; seed++) {
      RandomState random = random(level, generator, seed);
      BlockPos spawn = IslandSpawn.find(level, generator, random);
      test.assertTrue(spawn != null, "no spawn found on seed " + seed);
      Set<BlockPos> island = new HashSet<>();
      ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(spawn.atY(0)));
      while (!queue.isEmpty() && island.size() < 1024) {
        BlockPos at = queue.poll();
        int height = height(generator, level, random, at.getX(), at.getZ());
        Holder<Biome> biome =
            generator
                .getBiomeSource()
                .getNoiseBiome(
                    QuartPos.fromBlock(at.getX()),
                    QuartPos.fromBlock(Math.max(height, generator.getSeaLevel() + 1)),
                    QuartPos.fromBlock(at.getZ()),
                    random.sampler());
        if (height <= generator.getSeaLevel() && !biome.is(BiomeTags.IS_RIVER) || !island.add(at)) {
          continue;
        }
        test.assertTrue(
            biome.is(BiomeTags.IS_RIVER)
                || biome.value().getBaseTemperature() >= 0.15F
                || at.distChessboard(spawn.atY(0)) > 256,
            "seed " + seed + " has snow at " + at.toShortString() + ", spawn " + spawn);
        for (Direction way : Direction.Plane.HORIZONTAL) {
          queue.add(at.relative(way, 32));
        }
      }
      test.assertTrue(
          island.size() >= 64,
          "seed " + seed + " spawns on an islet of " + island.size() + " cells, 32 blocks each");
    }
    test.succeed();
  }

  @GameTest(maxTicks = 3600)
  public void openSeaBetweenSpawnAndEveryLaterTier(GameTestHelper test) {
    ServerLevel level = islandsLevel(test);
    NoiseBasedChunkGenerator generator = generator(level);
    for (long seed : SPAWN_SEEDS) {
      openSeaToEveryLaterTier(test, level, generator, seed);
    }
    test.succeed();
  }

  private static void openSeaToEveryLaterTier(
      GameTestHelper test, ServerLevel level, NoiseBasedChunkGenerator generator, long seed) {
    RandomState random = random(level, generator, seed);
    BlockPos spawn = IslandSpawn.find(level, generator, random);
    test.assertTrue(spawn != null, "no spawn found on seed " + seed);

    int size = (2 * GRID_RADIUS) / GRID_STEP + 1;
    Cell[][] cells = new Cell[size][size];
    for (int i = 0; i < size; i++) {
      for (int j = 0; j < size; j++) {
        int x = spawn.getX() - GRID_RADIUS + i * GRID_STEP;
        int z = spawn.getZ() - GRID_RADIUS + j * GRID_STEP;
        cells[i][j] = cell(generator, level, random, x, z);
      }
    }
    int spawnI = GRID_RADIUS / GRID_STEP;
    int spawnJ = GRID_RADIUS / GRID_STEP;
    test.assertTrue(cells[spawnI][spawnJ].land(), "seed " + seed + " spawn grid cell is not land");
    boolean[][] spawnIsland = new boolean[size][size];
    ArrayDeque<int[]> queue = new ArrayDeque<>();
    spawnIsland[spawnI][spawnJ] = true;
    queue.add(new int[] {spawnI, spawnJ});
    while (!queue.isEmpty()) {
      int[] at = queue.poll();
      for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
        int ni = at[0] + d[0];
        int nj = at[1] + d[1];
        if (ni < 0 || nj < 0 || ni >= size || nj >= size || spawnIsland[ni][nj]) {
          continue;
        }
        if (cells[ni][nj].land()) {
          spawnIsland[ni][nj] = true;
          queue.add(new int[] {ni, nj});
        }
      }
    }

    boolean anyLater = false;
    for (String tier : Tiers.LATER) {
      Cell nearest = null;
      long nearestSq = Long.MAX_VALUE;
      for (int i = 0; i < size; i++) {
        for (int j = 0; j < size; j++) {
          Cell cell = cells[i][j];
          if (!cell.land() || !tier.equals(cell.tier())) {
            continue;
          }
          test.assertFalse(
              spawnIsland[i][j],
              "seed "
                  + seed
                  + ": "
                  + tier
                  + " biome "
                  + cell.biome()
                  + " lies on the spawn island at "
                  + cell.x()
                  + ","
                  + cell.z());
          long dx = cell.x() - spawn.getX();
          long dz = cell.z() - spawn.getZ();
          long distance = dx * dx + dz * dz;
          if (distance < nearestSq) {
            nearestSq = distance;
            nearest = cell;
          }
        }
      }
      // A tier can lie beyond the grid on some seeds: a longer sail, not a land route.
      if (nearest == null) {
        continue;
      }
      anyLater = true;
      int openSea =
          longestOpenSea(
              generator, level, random, spawn.getX(), spawn.getZ(), nearest.x(), nearest.z());
      test.assertTrue(
          openSea >= MIN_OPEN_SEA,
          "seed "
              + seed
              + ": between spawn and the nearest "
              + tier
              + " island at "
              + nearest.x()
              + ","
              + nearest.z()
              + " the longest open sea is only "
              + openSea
              + " blocks");
    }
    test.assertTrue(
        anyLater, "seed " + seed + ": no later tier within " + GRID_RADIUS + " blocks of spawn");
  }

  private record Cell(int x, int z, boolean land, String biome, String tier) {}

  private static int longestOpenSea(
      ChunkGenerator generator,
      ServerLevel level,
      RandomState random,
      int x1,
      int z1,
      int x2,
      int z2) {
    double distance = Math.hypot(x2 - x1, z2 - z1);
    int samples = (int) Math.ceil(distance / 4);
    int run = 0;
    int longest = 0;
    for (int i = 0; i <= samples; i++) {
      double t = i / (double) samples;
      int x = (int) Math.round(x1 + (x2 - x1) * t);
      int z = (int) Math.round(z1 + (z2 - z1) * t);
      int height = height(generator, level, random, x, z);
      boolean sea = height <= generator.getSeaLevel();
      if (sea) {
        Identifier biome =
            biome(generator.getBiomeSource(), random, x, generator.getSeaLevel() + 1, z);
        sea = isOcean(level, biome);
      }
      if (sea) {
        run++;
        longest = Math.max(longest, run);
      } else {
        run = 0;
      }
    }
    return (int) Math.round(longest * distance / samples);
  }

  private static boolean isOcean(ServerLevel level, Identifier id) {
    Holder<Biome> biome =
        level
            .registryAccess()
            .lookupOrThrow(Registries.BIOME)
            .get(net.minecraft.resources.ResourceKey.create(Registries.BIOME, id))
            .orElseThrow();
    return biome.is(BiomeTags.IS_OCEAN);
  }

  private static Cell cell(
      ChunkGenerator generator, ServerLevel level, RandomState random, int x, int z) {
    int height = height(generator, level, random, x, z);
    int y = Math.max(height, generator.getSeaLevel() + 1);
    Identifier biome = biome(generator.getBiomeSource(), random, x, y, z);
    return new Cell(
        x,
        z,
        height > generator.getSeaLevel(),
        biome.toString(),
        Tiers.TIER_OF.get(biome.toString()));
  }

  private static ServerLevel islandsLevel(GameTestHelper test) {
    ServerLevel level = test.getLevel().getServer().getLevel(ISLANDS);
    test.assertTrue(level != null, "the test world has no islands dimension");
    return level;
  }

  private static NoiseBasedChunkGenerator generator(ServerLevel level) {
    NoiseBasedChunkGenerator generator =
        (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
    return generator;
  }

  private static RandomState random(
      ServerLevel level, NoiseBasedChunkGenerator generator, long seed) {
    return RandomState.create(
        generator.generatorSettings().value(),
        level.registryAccess().lookupOrThrow(Registries.NOISE),
        seed);
  }

  private static int height(
      ChunkGenerator generator, ServerLevel level, RandomState random, int x, int z) {
    return generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
  }

  private static Identifier biome(BiomeSource source, RandomState random, int x, int y, int z) {
    return source
        .getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler())
        .unwrapKey()
        .orElseThrow()
        .identifier();
  }
}
