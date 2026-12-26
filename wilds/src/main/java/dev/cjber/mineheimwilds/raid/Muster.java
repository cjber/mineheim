package dev.cjber.mineheimwilds.raid;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Finds ground for a wave to gather on: out of sight, and with a way to the players. */
final class Muster {
  static final int NEAREST = 24;
  static final int FARTHEST = 40;

  private static final int TRIES = 80;
  private static final int PATHS = 12;

  /** A wave may gather where the way ends this close to a player. */
  static final int REACH = 16;

  private Muster() {}

  /**
   * A place 24 to 40 blocks from one of the players and no nearer to any other.
   *
   * @param reach how far from a player the way may end
   */
  static Optional<BlockPos> find(
      ServerLevel level, List<ServerPlayer> players, float angle, int reach) {
    RandomSource random = level.getRandom();
    List<BlockPos> hidden = new ArrayList<>();
    List<BlockPos> behind = new ArrayList<>();
    List<BlockPos> seen = new ArrayList<>();
    for (int i = 0; i < TRIES; i++) {
      ServerPlayer player = players.get(random.nextInt(players.size()));
      // Around the wanted side at first, then from anywhere.
      double turn = angle + (random.nextDouble() * 2 - 1) * Math.PI * Math.min(1, 0.2 + i / 40.0);
      double distance = NEAREST + 1 + random.nextDouble() * (FARTHEST - NEAREST - 2);
      BlockPos ground =
          ground(
              level,
              player.getX() + Math.cos(turn) * distance,
              player.getZ() + Math.sin(turn) * distance);
      Vec3 spot = Vec3.atBottomCenterOf(ground);
      if (!open(level, ground)
          || player.position().distanceTo(spot) > FARTHEST
          || players.stream().anyMatch(other -> other.position().distanceTo(spot) < NEAREST)) {
        continue;
      }
      Vec3 eyes = spot.add(0, 1.6, 0);
      if (players.stream().noneMatch(other -> canSee(level, other, eyes))) {
        hidden.add(ground);
      } else if (players.stream().noneMatch(other -> facing(other, eyes))) {
        behind.add(ground);
      } else {
        seen.add(ground);
      }
    }
    hidden.addAll(behind);
    hidden.addAll(seen);
    return hidden.stream()
        .limit(PATHS)
        .filter(spot -> leads(level, spot, players, reach))
        .findFirst();
  }

  /** A place for one of the wave beside the others. */
  static BlockPos beside(ServerLevel level, BlockPos muster) {
    RandomSource random = level.getRandom();
    for (int i = 0; i < 12; i++) {
      BlockPos spot =
          ground(
              level,
              muster.getX() + random.nextIntBetweenInclusive(-4, 4),
              muster.getZ() + random.nextIntBetweenInclusive(-4, 4));
      if (Math.abs(spot.getY() - muster.getY()) <= 3 && open(level, spot)) {
        return spot;
      }
    }
    return muster;
  }

  private static BlockPos ground(ServerLevel level, double x, double z) {
    return level.getHeightmapPos(
        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z));
  }

  private static boolean open(ServerLevel level, BlockPos pos) {
    return level.isPositionEntityTicking(pos)
        && level.getWorldBorder().isWithinBounds(pos)
        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
        && level.getFluidState(pos).isEmpty()
        && level.noCollision(AABB.ofSize(Vec3.atBottomCenterOf(pos).add(0, 1.4, 0), 1.4, 2.6, 1.4));
  }

  private static boolean canSee(ServerLevel level, ServerPlayer player, Vec3 spot) {
    return level
            .clip(
                new ClipContext(
                    player.getEyePosition(),
                    spot,
                    ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE,
                    player))
            .getType()
        == HitResult.Type.MISS;
  }

  private static boolean facing(ServerPlayer player, Vec3 spot) {
    return player.getViewVector(1).dot(spot.subtract(player.getEyePosition()).normalize()) > 0.3;
  }

  private static boolean leads(
      ServerLevel level, BlockPos spot, List<ServerPlayer> players, int reach) {
    Zombie scout = EntityType.ZOMBIE.create(level, EntitySpawnReason.EVENT);
    if (scout == null) {
      return false;
    }
    scout.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(RaidMobs.SEEKING_RANGE);
    // It never ticks, so it has to be told to search as far as a raider does.
    scout.getNavigation().updatePathfinderMaxVisitedNodes();
    scout.getNavigation().setCanOpenDoors(true);
    scout.snapTo(Vec3.atBottomCenterOf(spot));
    scout.setOnGround(true);
    return players.stream()
        .anyMatch(player -> {
          Path path = scout.getNavigation().createPath(player, 1);
          return path != null && (path.canReach() || path.getDistToTarget() <= reach);
        });
  }
}
