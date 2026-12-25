package dev.cjber.mineheimwilds.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.world.level.biome.Biome;

/** Gives a test its own biome, above and below its blocks. */
final class Surface {
  private Surface() {}

  static void set(GameTestHelper helper, ResourceKey<Biome> biome) {
    fill(helper, biome, -4, 24);
  }

  static void fill(GameTestHelper helper, ResourceKey<Biome> biome, int fromY, int toY) {
    FillBiomeCommand.fill(
            helper.getLevel(),
            helper.absolutePos(new BlockPos(-3, fromY, -3)),
            helper.absolutePos(new BlockPos(10, toY, 10)),
            helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome))
        .ifRight(error -> {
          throw new IllegalStateException(error);
        });
  }
}
