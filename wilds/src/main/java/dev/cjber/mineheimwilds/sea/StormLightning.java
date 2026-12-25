package dev.cjber.mineheimwilds.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lightning that strikes the water around a vessel in a thunderstorm. It is only for show. */
final class StormLightning {
  private static final int INTERVAL = 20;
  private static final int ONE_IN = 15;
  private static final float OUT_AT_SEA = 0.6f;

  private StormLightning() {}

  static void tick(ServerLevel level) {
    if (level.getGameTime() % INTERVAL != 0 || !level.isThundering()) {
      return;
    }
    RandomSource random = level.getRandom();
    for (ServerPlayer player : level.players()) {
      if (random.nextInt(ONE_IN) == 0
          && Sea.vessel(player) != null
          && Sea.openness(level, player.blockPosition()) > OUT_AT_SEA) {
        strike(level, player.blockPosition(), random);
      }
    }
  }

  private static void strike(ServerLevel level, BlockPos middle, RandomSource random) {
    double angle = random.nextDouble() * Math.PI * 2;
    double distance = Mth.nextDouble(random, 24, 56);
    BlockPos column =
        middle.offset(
            Mth.floor(Math.cos(angle) * distance), 0, Mth.floor(Math.sin(angle) * distance));
    if (!level.isLoaded(column)) {
      return;
    }
    BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
    if (!Sea.isWater(level, top.below())) {
      return;
    }
    var bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
    if (bolt != null) {
      bolt.snapTo(top.getBottomCenter());
      bolt.setVisualOnly(true);
      level.addFreshEntity(bolt);
    }
  }
}
