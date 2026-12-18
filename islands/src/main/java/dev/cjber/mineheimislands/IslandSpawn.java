package dev.cjber.mineheimislands;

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
 * Finds spawn on a Meadows island, with no other tier's land around it, so a new world starts on
 * land in the first tier and the later tiers always lie across open sea.
 */
public final class IslandSpawn {
  public static final TagKey<Biome> SPAWN_BIOMES =
      TagKey.create(
          net.minecraft.core.registries.Registries.BIOME,
          Identifier.fromNamespaceAndPath("mineheim_islands", "spawn_biomes"));

  /** Chunks searched around the origin before falling back to the vanilla spawn. */
  private static final int MAX_CHUNK_RADIUS = 256;

  /** How far around the spawn chunk every land biome must belong to the spawn tier. */
  private static final int CLEAR_RADIUS = 384;

  private static final int CLEAR_STEP = 128;

  private IslandSpawn() {}

  public static BlockPos find(ServerLevel level, NoiseBasedChunkGenerator generator) {
    return find(level, generator, level.getChunkSource().randomState());
  }

  public static BlockPos find(
      ServerLevel level, NoiseBasedChunkGenerator generator, RandomState random) {
    BiomeSource biomes = generator.getBiomeSource();
    int seaLevel = generator.getSeaLevel();
    for (int radius = 0; radius <= MAX_CHUNK_RADIUS; radius++) {
      for (int dx = -radius; dx <= radius; dx++) {
        for (int dz = -radius; dz <= radius; dz++) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
            continue;
          }
          int x = dx * 16 + 8;
          int z = dz * 16 + 8;
          int height =
              generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
          if (height <= seaLevel) {
            continue;
          }
          Holder<Biome> biome = biome(biomes, random, x, height, z);
          if (!biome.is(SPAWN_BIOMES) || !clearAround(level, generator, random, biomes, x, z)) {
            continue;
          }
          return new BlockPos(x, height, z);
        }
      }
    }
    return null;
  }

  /** True when every sampled column around the point is spawn-tier land, sea or river. */
  private static boolean clearAround(
      ServerLevel level,
      NoiseBasedChunkGenerator generator,
      RandomState random,
      BiomeSource biomes,
      int x,
      int z) {
    for (int ox = -CLEAR_RADIUS; ox <= CLEAR_RADIUS; ox += CLEAR_STEP) {
      for (int oz = -CLEAR_RADIUS; oz <= CLEAR_RADIUS; oz += CLEAR_STEP) {
        Holder<Biome> biome = biome(biomes, random, x + ox, generator.getSeaLevel() + 1, z + oz);
        if (!biome.is(SPAWN_BIOMES)
            && !biome.is(BiomeTags.IS_OCEAN)
            && !biome.is(BiomeTags.IS_RIVER)) {
          return false;
        }
      }
    }
    return true;
  }

  private static Holder<Biome> biome(BiomeSource source, RandomState random, int x, int y, int z) {
    return source.getNoiseBiome(
        QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler());
  }
}
