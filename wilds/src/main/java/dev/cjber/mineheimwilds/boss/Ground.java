package dev.cjber.mineheimwilds.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Finds the ground, so that what a boss calls up stands on it. */
public final class Ground {
  private static final int DEPTH = 12;

  /** How high over a target the things from the sky start. */
  public static final int SKY = 14;

  private Ground() {}

  /** The top of the first block at or below a height, or that height over a deep drop. */
  public static double below(BlockGetter level, double x, double y, double z) {
    BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 0.5, z).mutable();
    for (int i = 0; i < DEPTH; i++) {
      VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
      if (!shape.isEmpty()) {
        double top = pos.getY() + shape.max(Direction.Axis.Y);
        if (top <= y + 1.01) {
          return top;
        }
      }
      pos.move(Direction.DOWN);
    }
    return y;
  }

  /** The ground an entity stands on, also when only its edge rests on a block. */
  static double under(Entity entity) {
    if (entity.isInWater()) {
      return entity.getY();
    }
    double half = entity.getBbWidth() / 2 - 0.01;
    double x = entity.getX();
    double y = entity.getY();
    double z = entity.getZ();
    double edges =
        Math.max(
            Math.max(below(entity, x - half, y, z - half), below(entity, x + half, y, z - half)),
            Math.max(below(entity, x - half, y, z + half), below(entity, x + half, y, z + half)));
    return Math.max(y - DEPTH, Math.max(below(entity, x, y, z), edges));
  }

  /** What something falling from the sky hits near a target: the ground, or a roof over it. */
  static Vec3 struckFromSky(Entity target, double x, double z) {
    double y = target.getY() + target.getBbHeight() / 2;
    Vec3 top = new Vec3(x, y + SKY, z);
    BlockHitResult hit =
        target
            .level()
            .clip(
                new ClipContext(
                    top,
                    new Vec3(x, y - DEPTH, z),
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    CollisionContext.empty()));
    return hit.getType() == HitResult.Type.MISS ? new Vec3(x, under(target), z) : hit.getLocation();
  }

  private static double below(Entity entity, double x, double y, double z) {
    double top = below(entity.level(), x, y, z);
    return top == y && !entity.onGround() ? Double.NEGATIVE_INFINITY : top;
  }
}
