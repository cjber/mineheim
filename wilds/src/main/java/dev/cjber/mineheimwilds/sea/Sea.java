package dev.cjber.mineheimwilds.sea;

import dev.cjber.mineheimwilds.MineheimWilds;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Where the open sea is, how hard it storms there, and which way the wind blows. */
public final class Sea {
  public static final TagKey<Biome> SERPENT_WATERS =
      TagKey.create(Registries.BIOME, MineheimWilds.id("serpent_waters"));

  /** Blocks per tick the wind moves a vessel in full thunder. A rowed boat makes about 0.4. */
  public static final double GALE = 0.1;

  /** Water this deep all around is deep enough for a serpent. */
  static final int DEEP = 8;

  private static final int COAST = 8;
  private static final int OPEN_SEA = 48;
  private static final int DAY = 24000;

  private Sea() {}

  public static void register() {
    SeaItems.register();
    ServerTickEvents.END_LEVEL_TICK.register(SerpentSpawner::tick);
    ServerTickEvents.END_LEVEL_TICK.register(StormLightning::tick);
    ServerTickEvents.END_LEVEL_TICK.register(Sea::endLostHunts);
    ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> track(entity, level));
    ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
      // One that is unloaded but not removed stays listed, for endLostHunts to find.
      if (entity.isRemoved()) {
        untrack(entity, level);
      }
    });
  }

  /**
   * Removes the serpents that no longer move because everyone has gone. The game would keep them in
   * memory, since it only unloads what it can save, and the hunt would go on years later.
   */
  private static void endLostHunts(ServerLevel level) {
    List<Serpent> serpents = ((SerpentLevel) level).mineheim_wilds$serpents();
    for (Serpent serpent : List.copyOf(serpents)) {
      // One that has yet to move may be waiting for its waters to load.
      if (serpent.tickCount > 0 && !level.isPositionEntityTicking(serpent.blockPosition())) {
        serpent.discard();
        serpents.remove(serpent);
      }
    }
  }

  /** Lets the level find the serpent's body, which is not made of entities of its own. */
  public static void track(Entity entity, Level level) {
    if (entity instanceof Serpent serpent) {
      ((SerpentLevel) level).mineheim_wilds$serpents().add(serpent);
    }
  }

  public static void untrack(Entity entity, Level level) {
    if (entity instanceof Serpent serpent) {
      ((SerpentLevel) level).mineheim_wilds$serpents().remove(serpent);
    }
  }

  /** 0 on land and along the coast, rising to 1 where no land lies within 48 blocks. */
  public static float openness(Level level, BlockPos pos) {
    if (!isOcean(level, pos.getX(), pos.getY(), pos.getZ())) {
      return 0;
    }
    for (int distance = COAST; distance <= OPEN_SEA; distance += COAST) {
      for (int turn = 0; turn < 8; turn++) {
        double angle = turn * Math.PI / 4;
        int x = pos.getX() + Mth.floor(Math.cos(angle) * distance);
        int z = pos.getZ() + Mth.floor(Math.sin(angle) * distance);
        if (!isOcean(level, x, pos.getY(), z)) {
          return (distance - COAST) / (float) (OPEN_SEA - COAST);
        }
      }
    }
    return 1;
  }

  private static boolean isOcean(Level level, int x, int y, int z) {
    return level
        .getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z))
        .is(BiomeTags.IS_OCEAN);
  }

  /** How hard it storms here: 0 in fair weather, half in rain and 1 in thunder on open sea. */
  public static float storm(Level level, BlockPos pos) {
    float weather = (level.getRainLevel(1) + level.getThunderLevel(1)) / 2;
    return weather <= 0 ? 0 : weather * openness(level, pos);
  }

  /** The way the wind blows. It turns by itself, a full circle in a day or two. */
  public static Vec3 windDirection(long time) {
    double angle =
        time * Math.PI * 1.4 / DAY + Math.sin(time / 3700.0) * 1.1 + Math.sin(time / 9100.0) * 0.8;
    return new Vec3(Math.cos(angle), 0, Math.sin(angle));
  }

  public static Vec3 wind(Level level, BlockPos pos) {
    return windDirection(level.getGameTime()).scale(GALE * storm(level, pos));
  }

  /** Shoves a vessel that someone is aboard. An empty boat stays where it was left. */
  public static void blow(AbstractBoat boat) {
    Level level = boat.level();
    if (!level.isRaining()
        || !boat.isLocalInstanceAuthoritative()
        || !level.containsAnyLiquid(boat.getBoundingBox())) {
      return;
    }
    for (Entity passenger : boat.getIndirectPassengers()) {
      if (passenger instanceof Player) {
        Vec3 wind = wind(level, boat.blockPosition());
        if (wind.lengthSqr() > 0) {
          boat.move(MoverType.SELF, wind);
        }
        return;
      }
    }
  }

  /** The boat or ship a player sits in or stands on. */
  static @Nullable AbstractBoat vessel(Player player) {
    if (player.getRootVehicle() instanceof AbstractBoat boat) {
      return boat;
    }
    AABB near = player.getBoundingBox().inflate(1);
    for (AbstractBoat boat :
        player.level().getEntitiesOfClass(AbstractBoat.class, near.inflate(12))) {
      if (boat.getPassengersAndSelf()
          .anyMatch(
              part -> !(part instanceof LivingEntity) && part.getBoundingBox().intersects(near))) {
        return boat;
      }
    }
    return null;
  }

  /** True for a vessel out at sea and for all aboard, whom lightning neither burns nor sinks. */
  public static boolean sparesFromLightning(Entity entity) {
    Entity boat = entity.getRootVehicle();
    if (entity instanceof Player player && !(boat instanceof AbstractBoat)) {
      boat = vessel(player);
    }
    return boat instanceof AbstractBoat && openness(boat.level(), boat.blockPosition()) > 0;
  }

  /** How far a vessel's hull reaches from its middle in a flat direction. */
  static double reach(Entity vessel, Vec3 direction) {
    return vessel
        .getPassengersAndSelf()
        .filter(part -> part == vessel || !(part instanceof LivingEntity))
        .mapToDouble(part ->
            part.position().subtract(vessel.position()).dot(direction) + part.getBbWidth() / 2)
        .max()
        .orElse(0);
  }

  /** The height of the water's surface at or just below a point, or null over dry land. */
  public static @Nullable Double surface(Level level, Vec3 near) {
    BlockPos.MutableBlockPos pos = BlockPos.containing(near).mutable();
    if (!level.isLoaded(pos)) {
      return null;
    }
    int limit = 16;
    while (!isWater(level, pos)) {
      if (limit-- == 0) {
        return null;
      }
      pos.move(0, -1, 0);
    }
    while (isWater(level, pos)) {
      pos.move(0, 1, 0);
    }
    return pos.getY() - 0.11;
  }

  /** True when the water is deep under a point and on every side of it. */
  static boolean isDeep(Level level, Vec3 middle, double surface) {
    int top = Mth.floor(surface);
    for (int[] side : new int[][] {{0, 0}, {12, 0}, {-12, 0}, {0, 12}, {0, -12}}) {
      BlockPos.MutableBlockPos pos =
          BlockPos.containing(middle.x + side[0], top, middle.z + side[1]).mutable();
      if (!level.isLoaded(pos)) {
        return false;
      }
      for (int depth = 0; depth < DEEP; depth++) {
        if (!isWater(level, pos)) {
          return false;
        }
        pos.move(0, -1, 0);
      }
    }
    return true;
  }

  static boolean isWater(Level level, BlockPos pos) {
    return level.getFluidState(pos).is(FluidTags.WATER);
  }
}
