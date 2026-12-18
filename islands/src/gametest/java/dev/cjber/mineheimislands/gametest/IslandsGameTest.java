package dev.cjber.mineheimislands.gametest;

import dev.cjber.mineheimislands.IslandSpawn;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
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

  private static final Map<String, String> TIER = new HashMap<>();

  static {
    for (String b :
        new String[] {
          "plains",
          "sunflower_plains",
          "meadow",
          "forest",
          "flower_forest",
          "birch_forest",
          "old_growth_birch_forest",
          "cherry_grove",
          "beach",
          "snowy_beach",
          "snowy_plains",
          "ice_spikes",
          "stony_shore",
          "mushroom_fields"
        }) {
      TIER.put("minecraft:" + b, "Meadows");
    }
    for (String b :
        new String[] {
          "dark_forest",
          "pale_garden",
          "taiga",
          "old_growth_pine_taiga",
          "old_growth_spruce_taiga",
          "snowy_taiga"
        }) {
      TIER.put("minecraft:" + b, "Black Forest");
    }
    for (String b : new String[] {"swamp", "mangrove_swamp"}) {
      TIER.put("minecraft:" + b, "Swamp");
    }
    for (String b :
        new String[] {
          "grove",
          "snowy_slopes",
          "jagged_peaks",
          "frozen_peaks",
          "stony_peaks",
          "windswept_hills",
          "windswept_forest",
          "windswept_gravelly_hills",
          "deep_dark",
          "dripstone_caves",
          "lush_caves"
        }) {
      TIER.put("minecraft:" + b, "Mountains");
    }
    for (String b :
        new String[] {
          "savanna",
          "savanna_plateau",
          "windswept_savanna",
          "badlands",
          "eroded_badlands",
          "wooded_badlands",
          "desert",
          "jungle",
          "sparse_jungle",
          "bamboo_jungle"
        }) {
      TIER.put("minecraft:" + b, "Plains");
    }
  }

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
          "Meadows".equals(TIER.get(biome.toString())),
          "seed " + seed + " spawn biome is " + biome + ", not a Meadows biome");
    }
    test.succeed();
  }

  @GameTest(maxTicks = 3600)
  public void openSeaBetweenSpawnAndEveryLaterTier(GameTestHelper test) {
    ServerLevel level = islandsLevel(test);
    NoiseBasedChunkGenerator generator = generator(level);
    RandomState random = random(level, generator, 0L);
    BlockPos spawn = IslandSpawn.find(level, generator, random);
    test.assertTrue(spawn != null, "no spawn found on the default seed");
    int spawnHeight = height(generator, level, random, spawn.getX(), spawn.getZ());
    test.assertTrue(spawnHeight > generator.getSeaLevel(), "spawn is not on land");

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
    test.assertTrue(cells[spawnI][spawnJ].land(), "spawn grid cell is not land");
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

    for (String tier : new String[] {"Black Forest", "Swamp", "Mountains", "Plains"}) {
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
              tier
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
      test.assertTrue(
          nearest != null, "no " + tier + " island within " + GRID_RADIUS + " blocks of spawn");
      int openSea =
          longestOpenSea(
              generator, level, random, spawn.getX(), spawn.getZ(), nearest.x(), nearest.z());
      test.assertTrue(
          openSea >= MIN_OPEN_SEA,
          "between spawn and the nearest "
              + tier
              + " island at "
              + nearest.x()
              + ","
              + nearest.z()
              + " the longest open sea is only "
              + openSea
              + " blocks");
    }
    test.succeed();
  }

  private record Cell(int x, int z, int height, String biome, String tier) {
    boolean land() {
      return height > 63;
    }
  }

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
    return new Cell(x, z, height, biome.toString(), TIER.get(biome.toString()));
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
