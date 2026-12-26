package dev.cjber.mineheimwilds;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Which tier a place belongs to. */
public final class Tiers {
  private Tiers() {}

  /**
   * The tier of the surface biome above or below a position in a loaded chunk, or empty outside the
   * overworld. A biome in no tier counts as Meadows.
   */
  public static Optional<Tier> at(Level level, BlockPos pos) {
    if (level.dimension() != Level.OVERWORLD) {
      return Optional.empty();
    }
    // The ores use the surface as it generated, which is not kept. Sea level stands in for it where
    // a quarry has since lowered the ground, so the pit does not take the biome of a cave.
    int surface =
        Math.max(
            level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()),
            level.getSeaLevel());
    Holder<Biome> biome = level.getBiome(pos.atY(surface));
    for (Tier tier : Tier.values()) {
      if (biome.is(tier.biomes())) {
        return Optional.of(tier);
      }
    }
    return Optional.of(Tier.MEADOWS);
  }
}
