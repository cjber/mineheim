package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

/** Stands in for the boss package until it is merged: replace summon with Bosses.summon. */
final class SummonStandIn {
  private SummonStandIn() {}

  /** Null when the world did not take the boss. */
  static @Nullable Entity summon(ServerLevel level, BlockPos altar, Boss boss) {
    return type(boss).spawn(level, altar.above(), EntitySpawnReason.TRIGGERED);
  }

  static EntityType<?> type(Boss boss) {
    return BuiltInRegistries.ENTITY_TYPE
        .getOptional(MineheimWilds.id(boss.id()))
        .orElse(EntityType.RAVAGER);
  }
}
