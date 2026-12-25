package dev.cjber.mineheimportals;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Remembers an entity that arrived inside a portal opening until it steps out. */
final class PortalArrival {
  private record Guard(PortalNetwork.Key key, long tick) {}

  private static final Map<UUID, Guard> GUARDS = new HashMap<>();

  private PortalArrival() {}

  static void mark(Entity entity, PortalNetwork.Key key, long tick) {
    GUARDS.put(entity.getUUID(), new Guard(key, tick));
  }

  /**
   * True while the entity is still in the opening it arrived in. The entityInside calls run every
   * tick the entity overlaps the trigger volume, so a gap of a tick means it stepped out.
   */
  static boolean hold(Entity entity, ServerLevel level, PortalNetwork.Key key) {
    Guard guard = GUARDS.get(entity.getUUID());
    if (guard == null) {
      return false;
    }
    long now = level.getGameTime();
    if (guard.key.equals(key) && now - guard.tick <= 1) {
      GUARDS.put(entity.getUUID(), new Guard(key, now));
      return true;
    }
    GUARDS.remove(entity.getUUID());
    return false;
  }
}
