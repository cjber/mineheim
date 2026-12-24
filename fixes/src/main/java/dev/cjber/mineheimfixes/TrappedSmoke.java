package dev.cjber.mineheimfixes;

import com.firewood.registry.ModBlocks;
import com.firewood.world.VentilationHelper;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where the smoke of a fire with no way out can drift. */
public final class TrappedSmoke {
  private TrappedSmoke() {}

  /**
   * The blocks inside the box that smoke reaches from the fire and its chimney without passing a
   * wall. Under the open sky it rises away.
   */
  public static Set<BlockPos> reach(
      Level level, AABB box, BlockPos burner, VentilationHelper.SmokeFlowResult flow) {
    Set<BlockPos> sources = new HashSet<>(flow.outletCaps());
    // A chimney that fails backs up into the room its fire is in.
    sources.add(mouth(level, burner));
    // The end of a chimney with no cap. Any other blocked position is only the fire's own column.
    if (flow.blockedPos() != null && isPipe(level, flow.blockedPos())) {
      sources.add(flow.blockedPos());
    }
    Set<BlockPos> smoke = new HashSet<>(sources);
    Queue<BlockPos> queue = new ArrayDeque<>(sources);
    while (!queue.isEmpty()) {
      BlockPos from = queue.remove();
      // Smoke leaves a fire or a pipe's end on every side, whatever the block's shape.
      boolean free = sources.contains(from) && (from.equals(burner) || isPipe(level, from));
      for (Direction direction : Direction.values()) {
        BlockPos to = from.relative(direction);
        if (box.contains(to.getCenter())
            && !smoke.contains(to)
            && (free || !bars(level, from, direction))
            && enters(level, to, direction.getOpposite())) {
          smoke.add(to);
          queue.add(to);
        }
      }
    }
    return smoke;
  }

  /** A furnace built into a wall smokes from its face, not out of its back. */
  private static BlockPos mouth(Level level, BlockPos burner) {
    BlockState state = level.getBlockState(burner);
    if (state.isSolidRender() && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
      Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
      BlockPos front = burner.relative(facing);
      if (!isPipe(level, front) && !bars(level, front, facing.getOpposite())) {
        return front;
      }
    }
    return burner;
  }

  private static boolean enters(Level level, BlockPos pos, Direction side) {
    // A pipe through a roof is not a hole in it.
    return !isPipe(level, pos) && !bars(level, pos, side) && !underOpenSky(level, pos);
  }

  /** Not {@code canSeeSky}, which looks through a skylight that still holds the smoke in. */
  private static boolean underOpenSky(Level level, BlockPos pos) {
    return pos.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
  }

  private static boolean isPipe(Level level, BlockPos pos) {
    return ModBlocks.isSmokeNode(level.getBlockState(pos));
  }

  /**
   * Whether smoke cannot cross the block's side: a full block, the side a closed door, slab or
   * carpet lies against, or a joined pane, which stands in the middle and bars both sides.
   */
  private static boolean bars(Level level, BlockPos pos, Direction side) {
    BlockState state = level.getBlockState(pos);
    VoxelShape shape = state.getCollisionShape(level, pos);
    if (shape.isEmpty()) {
      return false;
    }
    if (Block.isFaceFull(shape, side)) {
      return true;
    }
    if (Block.isFaceFull(shape, side.getOpposite())) {
      return false;
    }
    VoxelShape shadow = Shapes.empty();
    for (AABB part : shape.toAabbs()) {
      AABB stretched =
          switch (side.getAxis()) {
            case X -> new AABB(0, part.minY, part.minZ, 1, part.maxY, part.maxZ);
            case Y -> new AABB(part.minX, 0, part.minZ, part.maxX, 1, part.maxZ);
            case Z -> new AABB(part.minX, part.minY, 0, part.maxX, part.maxY, 1);
          };
      // Fences and walls collide above their own block.
      stretched = stretched.intersect(new AABB(0, 0, 0, 1, 1, 1));
      shadow = Shapes.joinUnoptimized(shadow, Shapes.create(stretched), BooleanOp.OR);
    }
    return Block.isShapeFullBlock(shadow);
  }
}
