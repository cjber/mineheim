package dev.cjber.mineheimislands.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The biome tiers of the Mineheim world, mirrored by pack/config/regional-resources.json. */
final class Tiers {
  static final String MEADOWS = "Meadows";
  static final String BLACK_FOREST = "Black Forest";
  static final String SWAMP = "Swamp";
  static final String MOUNTAINS = "Mountains";
  static final String PLAINS = "Plains";
  static final List<String> ALL = List.of(MEADOWS, BLACK_FOREST, SWAMP, MOUNTAINS, PLAINS);
  static final List<String> LATER = List.of(BLACK_FOREST, SWAMP, MOUNTAINS, PLAINS);

  private static final Map<String, List<String>> BY_TIER = new LinkedHashMap<>();
  static final Map<String, String> TIER_OF = new LinkedHashMap<>();

  static {
    put(
        MEADOWS,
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
        "mushroom_fields");
    put(
        BLACK_FOREST,
        "dark_forest",
        "pale_garden",
        "taiga",
        "old_growth_pine_taiga",
        "old_growth_spruce_taiga",
        "snowy_taiga");
    put(SWAMP, "swamp", "mangrove_swamp");
    put(
        MOUNTAINS,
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
        "lush_caves");
    put(
        PLAINS,
        "savanna",
        "savanna_plateau",
        "windswept_savanna",
        "badlands",
        "eroded_badlands",
        "wooded_badlands",
        "desert",
        "jungle",
        "sparse_jungle",
        "bamboo_jungle");
  }

  private Tiers() {}

  private static void put(String tier, String... biomes) {
    List<String> ids = new ArrayList<>();
    for (String biome : biomes) {
      String id = "minecraft:" + biome;
      ids.add(id);
      TIER_OF.put(id, tier);
    }
    BY_TIER.put(tier, ids);
  }

  static List<String> biomes(String tier) {
    return BY_TIER.get(tier);
  }
}
