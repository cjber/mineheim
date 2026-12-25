package dev.cjber.mineheimportals;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Remembers whoever arrived, or joined the world, inside a portal opening until they step out. */
final class PortalArrival {
  private record Guard(PortalNetwork.Key key, long tick) {}

  /** A player first seen in an opening this soon after joining did not walk in. */
  private static final int JOIN_TICKS = 20;

  private static final Map<UUID, Guard> GUARDS = new HashMap<>();

  private PortalArrival() {}

  static void mark(Entity entity, PortalNetwork.Key key, long tick) {
    // Riders too, so that getting off inside the opening does not send them back.
    entity
        .getSelfAndPassengers()
        .forEach(traveller -> GUARDS.put(traveller.getUUID(), new Guard(key, tick)));
  }

  /**
   * True while the entity is still in the opening it arrived in. The entityInside calls run every
   * tick the entity overlaps the trigger volume, so a gap of a tick means it stepped out.
   */
  static boolean hold(Entity entity, ServerLevel level, PortalNetwork.Key key) {
    long now = level.getGameTime();
    if (entity instanceof ServerPlayer && entity.tickCount <= JOIN_TICKS) {
      mark(entity, key, now);
      return true;
    }
    Guard guard = GUARDS.get(entity.getUUID());
    if (guard == null) {
      return false;
    }
    if (guard.key.equals(key) && now - guard.tick <= 1) {
      mark(entity, key, now);
      return true;
    }
    GUARDS.remove(entity.getUUID());
    return false;
  }
}
