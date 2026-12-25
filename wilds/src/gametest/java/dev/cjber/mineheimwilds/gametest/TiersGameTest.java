package dev.cjber.mineheimwilds.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.Tiers;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

/** The tier of a place is the tier of the ores in the ground there. */
public final class TiersGameTest {
  private static final BlockPos SPOT = new BlockPos(4, 1, 4);

  @GameTest
  public void eachTierHasTheBiomesOfItsOre(GameTestHelper helper) throws IOException {
    Map<String, Tier> ores =
        Map.of(
            "coal", Tier.MEADOWS,
            "copper", Tier.BLACK_FOREST,
            "iron", Tier.SWAMP,
            "gold", Tier.MOUNTAINS,
            "emerald", Tier.MOUNTAINS,
            "diamond", Tier.PLAINS,
            "redstone", Tier.PLAINS,
            "lapis", Tier.PLAINS);
    try (Reader reader =
        new InputStreamReader(
            TiersGameTest.class.getResourceAsStream("/regional-resources.json"),
            StandardCharsets.UTF_8)) {
      for (JsonElement element :
          JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("resources")) {
        JsonObject ore = element.getAsJsonObject();
        String id = ore.get("id").getAsString();
        Set<String> expected = new TreeSet<>();
        ore.getAsJsonArray("biomes").forEach(biome -> expected.add(biome.getAsString()));
        Set<String> actual = new TreeSet<>();
        helper
            .getLevel()
            .registryAccess()
            .lookupOrThrow(Registries.BIOME)
            .getTagOrEmpty(ores.get(id).biomes())
            .forEach(biome -> actual.add(biome.getRegisteredName()));
        helper.assertValueEqual(expected, actual, "biomes of " + id);
      }
    }
    helper.succeed();
  }

  @GameTest
  public void caveBelongsToTheSurfaceAboveIt(GameTestHelper helper) {
    Surface.fill(helper, Biomes.LUSH_CAVES, -4, 4);
    Surface.fill(helper, Biomes.DESERT, 8, 24);
    BlockPos roof = helper.absolutePos(SPOT.above(16));
    helper.getLevel().setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
    BlockPos cave = helper.absolutePos(SPOT.below());
    helper.assertTrue(
        helper.getLevel().getBiome(cave).is(Biomes.LUSH_CAVES), "the cave has its own biome");
    helper.assertValueEqual(
        Optional.of(Tier.PLAINS), Tiers.at(helper.getLevel(), cave), "tier of a cave in a desert");
    helper.getLevel().removeBlock(roof, false);
    helper.succeed();
  }

  @GameTest
  public void biomeInNoTierIsMeadows(GameTestHelper helper) {
    Surface.set(helper, Biomes.RIVER);
    helper.assertValueEqual(
        Optional.of(Tier.MEADOWS),
        Tiers.at(helper.getLevel(), helper.absolutePos(SPOT)),
        "tier of a river");
    helper.succeed();
  }

  @GameTest
  public void otherDimensionsHaveNoTier(GameTestHelper helper) {
    for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
      helper.assertValueEqual(
          Optional.empty(),
          Tiers.at(helper.getLevel().getServer().getLevel(dimension), BlockPos.ZERO),
          "tier in " + dimension.identifier());
    }
    helper.succeed();
  }
}
