package dev.cjber.mineheimislands.gametest;

import dev.cjber.regionalresources.RegionalResources;
import dev.cjber.regionalresources.config.RegionalConfig;
import dev.cjber.regionalresources.config.ResourceConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Checks the regional ore tiers in the default island generation world. */
public final class TierOresGameTest {
  private static final ResourceKey<Level> ISLANDS =
      ResourceKey.create(
          Registries.DIMENSION,
          Identifier.fromNamespaceAndPath("mineheim_islands_test", "islands"));

  private record Ore(String id, String tier, Block stone, Block deepslate, Set<String> replace) {}

  private static final List<Ore> ORES =
      List.of(
          ore(
              "coal",
              Tiers.MEADOWS,
              Blocks.COAL_ORE,
              Blocks.DEEPSLATE_COAL_ORE,
              "minecraft:ore_coal_lower",
              "minecraft:ore_coal_upper"),
          ore(
              "copper",
              Tiers.BLACK_FOREST,
              Blocks.COPPER_ORE,
              Blocks.DEEPSLATE_COPPER_ORE,
              "minecraft:ore_copper",
              "minecraft:ore_copper_large"),
          ore(
              "iron",
              Tiers.SWAMP,
              Blocks.IRON_ORE,
              Blocks.DEEPSLATE_IRON_ORE,
              "minecraft:ore_iron_small",
              "minecraft:ore_iron_middle",
              "minecraft:ore_iron_upper"),
          ore(
              "gold",
              Tiers.MOUNTAINS,
              Blocks.GOLD_ORE,
              Blocks.DEEPSLATE_GOLD_ORE,
              "minecraft:ore_gold",
              "minecraft:ore_gold_lower",
              "minecraft:ore_gold_extra"),
          ore(
              "emerald",
              Tiers.MOUNTAINS,
              Blocks.EMERALD_ORE,
              Blocks.DEEPSLATE_EMERALD_ORE,
              "minecraft:ore_emerald"),
          ore(
              "diamond",
              Tiers.PLAINS,
              Blocks.DIAMOND_ORE,
              Blocks.DEEPSLATE_DIAMOND_ORE,
              "minecraft:ore_diamond",
              "minecraft:ore_diamond_buried",
              "minecraft:ore_diamond_medium",
              "minecraft:ore_diamond_large"),
          ore(
              "redstone",
              Tiers.PLAINS,
              Blocks.REDSTONE_ORE,
              Blocks.DEEPSLATE_REDSTONE_ORE,
              "minecraft:ore_redstone",
              "minecraft:ore_redstone_lower"),
          ore(
              "lapis",
              Tiers.PLAINS,
              Blocks.LAPIS_ORE,
              Blocks.DEEPSLATE_LAPIS_ORE,
              "minecraft:ore_lapis",
              "minecraft:ore_lapis_buried"));

  private static Ore ore(String id, String tier, Block stone, Block deepslate, String... replace) {
    return new Ore(id, tier, stone, deepslate, Set.of(replace));
  }

  @GameTest(maxTicks = 1200)
  public void tierConfigCoversLandBiomesAndRemovesVanillaOres(GameTestHelper test) {
    ServerLevel level = test.getLevel();
    RegionalConfig config = RegionalResources.config();
    test.assertTrue(
        config.resources.size() == ORES.size(),
        "config has " + config.resources.size() + " resources, expected " + ORES.size());
    Map<String, ResourceConfig> byId = new HashMap<>();
    for (ResourceConfig resource : config.resources) {
      byId.put(resource.id, resource);
    }
    for (Ore ore : ORES) {
      ResourceConfig resource = byId.get(ore.id());
      test.assertTrue(resource != null, "config is missing " + ore.id());
      test.assertTrue(resource.isOre(), ore.id() + " is not an ore resource");
      test.assertTrue(
          resource.biomes.size() == Tiers.biomes(ore.tier()).size()
              && new HashSet<>(resource.biomes).equals(new HashSet<>(Tiers.biomes(ore.tier()))),
          ore.id() + " biomes " + resource.biomes + " are not the " + ore.tier() + " tier");
      test.assertTrue(resource.surfaceBiome, ore.id() + " does not use the surface biome rule");
      test.assertTrue(
          new HashSet<>(resource.replace).equals(ore.replace()),
          ore.id() + " replace list " + resource.replace + " differs from " + ore.replace());
      Block block =
          BuiltInRegistries.BLOCK.getOptional(Identifier.parse(resource.block)).orElseThrow();
      Block deepslate =
          BuiltInRegistries.BLOCK
              .getOptional(Identifier.parse(resource.deepslateBlock))
              .orElseThrow();
      test.assertTrue(block == ore.stone(), ore.id() + " block is " + resource.block);
      test.assertTrue(
          deepslate == ore.deepslate(), ore.id() + " deepslate is " + resource.deepslateBlock);
    }

    Set<String> tiered = new HashSet<>();
    for (String tier : Tiers.ALL) {
      for (String biome : Tiers.biomes(tier)) {
        test.assertTrue(tiered.add(biome), biome + " belongs to more than one tier");
      }
    }
    var biomeRegistry = level.registryAccess().lookupOrThrow(Registries.BIOME);
    int landBiomes = 0;
    for (Holder<Biome> biome : biomeRegistry.listElements().toList()) {
      if (!biome.is(BiomeTags.IS_OVERWORLD)
          || biome.is(BiomeTags.IS_OCEAN)
          || biome.is(BiomeTags.IS_RIVER)) {
        continue;
      }
      String id = biome.unwrapKey().orElseThrow().identifier().toString();
      landBiomes++;
      test.assertTrue(tiered.contains(id), "overworld land biome " + id + " has no tier");
    }
    test.assertTrue(landBiomes > 0, "no overworld land biomes found");

    Set<ResourceKey<PlacedFeature>> replaced = new HashSet<>();
    for (Ore ore : ORES) {
      for (String id : ore.replace()) {
        replaced.add(ResourceKey.create(Registries.PLACED_FEATURE, Identifier.parse(id)));
      }
    }
    for (Holder<Biome> biome : biomeRegistry.listElements().toList()) {
      if (!biome.is(BiomeTags.IS_OVERWORLD)) {
        continue;
      }
      String id = biome.unwrapKey().orElseThrow().identifier().toString();
      Set<ResourceKey<PlacedFeature>> present = new HashSet<>();
      for (var step : biome.value().getGenerationSettings().features()) {
        for (Holder<PlacedFeature> feature : step) {
          feature.unwrapKey().ifPresent(present::add);
        }
      }
      for (ResourceKey<PlacedFeature> key : replaced) {
        test.assertFalse(present.contains(key), id + " still places vanilla " + key.identifier());
      }
      test.assertTrue(
          present.contains(RegionalResources.REGIONAL_ORE_KEY),
          id + " does not place the regional ore feature");
    }
    test.succeed();
  }

  @GameTest(maxTicks = 6000)
  public void eachMetalGeneratesOnlyInItsTierBiomes(GameTestHelper test) {
    ServerLevel level = test.getLevel().getServer().getLevel(ISLANDS);
    test.assertTrue(level != null, "the test world has no islands dimension");
    test.assertTrue(level.getSeed() == 0L, "the default test seed is not 0");
    RegionalConfig config = RegionalResources.config();
    NoiseBasedChunkGenerator generator =
        (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
    RandomState random =
        RandomState.create(
            generator.generatorSettings().value(),
            level.registryAccess().lookupOrThrow(Registries.NOISE),
            level.getSeed());
    BiomeSource biomes = generator.getBiomeSource();

    Map<String, List<ChunkPos>> chunksByTier = new LinkedHashMap<>();
    for (String tier : Tiers.ALL) {
      chunksByTier.put(tier, new ArrayList<>());
    }
    int radiusChunks = 256;
    boolean complete = false;
    for (int cx = -radiusChunks; cx <= radiusChunks && !complete; cx += 4) {
      for (int cz = -radiusChunks; cz <= radiusChunks && !complete; cz += 4) {
        ChunkPos chunk = new ChunkPos(cx, cz);
        int x = cx * 16 + 8;
        int z = cz * 16 + 8;
        Identifier biome = surfaceBiome(biomes, random, x, z);
        String tier = Tiers.TIER_OF.get(biome.toString());
        if (tier == null) {
          continue;
        }
        List<ChunkPos> found = chunksByTier.get(tier);
        if (found.size() < ORES.size() && uniformTier(biomes, random, chunk, tier)) {
          found.add(chunk);
          complete = chunksByTier.values().stream().allMatch(list -> list.size() >= ORES.size());
        }
      }
    }
    for (String tier : Tiers.ALL) {
      test.assertTrue(
          chunksByTier.get(tier).size() >= ORES.size(),
          "only found "
              + chunksByTier.get(tier).size()
              + " uniform "
              + tier
              + " chunks near origin");
    }

    try {
      for (int oreIndex = 0; oreIndex < ORES.size(); oreIndex++) {
        Ore ore = ORES.get(oreIndex);
        ResourceConfig resource = null;
        for (ResourceConfig candidate : config.resources) {
          if (candidate.id.equals(ore.id())) {
            resource = candidate;
          }
        }
        test.assertTrue(resource != null, "config is missing " + ore.id());
        RegionalConfig single = new RegionalConfig();
        single.regionChunks = config.regionChunks;
        single.salt = config.salt;
        single.emptyWeight = 0.0;
        single.resources = new ArrayList<>(List.of(resource));
        RegionalResources.replaceConfig(single);
        for (String tier : Tiers.ALL) {
          ChunkPos found = chunksByTier.get(tier).get(oreIndex);
          LevelChunk chunk = level.getChunk(found.x(), found.z());
          Map<String, List<BlockPos>> foundOres = findOres(chunk);
          if (tier.equals(ore.tier())) {
            test.assertTrue(
                foundOres.containsKey(ore.id()),
                ore.id() + " generated no ore in its " + tier + " biome at " + found);
          } else {
            test.assertTrue(
                foundOres.isEmpty(),
                ore.id()
                    + " generated in the wrong "
                    + tier
                    + " biome at "
                    + found
                    + ": "
                    + foundOres.keySet());
          }
          for (Map.Entry<String, List<BlockPos>> entry : foundOres.entrySet()) {
            test.assertTrue(
                entry.getKey().equals(ore.id()),
                ore.id() + " chunk at " + found + " also has " + entry.getKey());
            for (BlockPos pos : entry.getValue()) {
              int surfaceY =
                  level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pos.getX(), pos.getZ());
              Identifier biome =
                  level
                      .getBiome(new BlockPos(pos.getX(), surfaceY, pos.getZ()))
                      .unwrapKey()
                      .orElseThrow()
                      .identifier();
              test.assertTrue(
                  ore.tier().equals(Tiers.TIER_OF.get(biome.toString())),
                  ore.id()
                      + " generated under "
                      + biome
                      + " in "
                      + tier
                      + " tier chunk at "
                      + found
                      + " ("
                      + pos.toShortString()
                      + ")");
            }
          }
        }
      }
    } finally {
      RegionalResources.replaceConfig(config);
    }
    test.succeed();
  }

  private static boolean uniformTier(
      BiomeSource source, RandomState random, ChunkPos chunk, String tier) {
    int minX = chunk.getMinBlockX();
    int minZ = chunk.getMinBlockZ();
    for (int ox : new int[] {0, 8, 15}) {
      for (int oz : new int[] {0, 8, 15}) {
        if (!tier.equals(
            Tiers.TIER_OF.get(surfaceBiome(source, random, minX + ox, minZ + oz).toString()))) {
          return false;
        }
      }
    }
    return true;
  }

  private static Identifier surfaceBiome(BiomeSource source, RandomState random, int x, int z) {
    return source
        .getNoiseBiome(
            QuartPos.fromBlock(x), QuartPos.fromBlock(256), QuartPos.fromBlock(z), random.sampler())
        .unwrapKey()
        .orElseThrow()
        .identifier();
  }

  private static Map<String, List<BlockPos>> findOres(LevelChunk chunk) {
    Map<Block, String> oreBlockIds = new HashMap<>();
    for (Ore ore : ORES) {
      oreBlockIds.put(ore.stone(), ore.id());
      oreBlockIds.put(ore.deepslate(), ore.id());
    }
    Map<String, List<BlockPos>> found = new HashMap<>();
    LevelChunkSection[] sections = chunk.getSections();
    int minY = chunk.getMinY();
    for (int index = 0; index < sections.length; index++) {
      LevelChunkSection section = sections[index];
      if (section.hasOnlyAir()) {
        continue;
      }
      for (int y = 0; y < 16; y++) {
        for (int x = 0; x < 16; x++) {
          for (int z = 0; z < 16; z++) {
            BlockState state = section.getBlockState(x, y, z);
            if (state.isAir()) {
              continue;
            }
            String id = oreBlockIds.get(state.getBlock());
            if (id != null) {
              found
                  .computeIfAbsent(id, key -> new ArrayList<>())
                  .add(
                      new BlockPos(
                          chunk.getPos().getMinBlockX() + x,
                          minY + index * 16 + y,
                          chunk.getPos().getMinBlockZ() + z));
            }
          }
        }
      }
    }
    return found;
  }
}
