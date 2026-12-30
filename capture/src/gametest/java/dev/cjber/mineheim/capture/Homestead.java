package dev.cjber.mineheim.capture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * The Norse homestead most scenes are set in, built on a wooded fjord shore of the capture seed: a
 * longhouse above the water, a path down to a jetty, a thatched store, a garden and a wood yard.
 * Every block comes from the pack.
 */
final class Homestead {
  /** The longhouse runs west to east; these are the outer faces of its walls. */
  static final int WEST = 2941;

  static final int EAST = 2963;
  static final int NORTH = 1795;
  static final int SOUTH = 1805;
  static final int RIDGE = (NORTH + SOUTH) / 2;
  static final int FLOOR = 72;
  static final int HEARTH = (WEST + EAST) / 2;

  /** The smithy's west side and back wall, in the yard before the longhouse door. */
  static final int SMITHY = WEST - 14;

  static final int SMITHY_BACK = RIDGE - 9;

  /** The jetty runs south from the shore. */
  static final int JETTY = 2955;

  static final int JETTY_END = 1837;
  static final int DECK = 63;

  /** Roof height above the floor by distance from the ridge: shallow eaves, steep crown. */
  private static final int[] ROOF = {12, 10, 8, 7, 6, 5, 4};

  private final MinecraftServer server;
  private final ServerLevel level;
  private final Random random = new Random(7);

  Homestead(MinecraftServer server) {
    this.server = server;
    this.level = server.overworld();
  }

  /** Fells every tree standing in the yard; the orphaned leaves are left to decay. */
  void fellTrees() {
    List<BlockPos> open = new ArrayList<>();
    for (int x = 2917; x <= 2985; x++) {
      for (int z = 1787; z <= 1823; z++) {
        for (int y = 60; y <= 110; y++) {
          BlockPos pos = new BlockPos(x, y, z);
          if (level.getBlockState(pos).is(BlockTags.LOGS)) {
            open.add(pos);
          }
        }
      }
    }
    Set<BlockPos> seen = new HashSet<>(open);
    while (!open.isEmpty()) {
      BlockPos pos = open.removeLast();
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
      for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
        if (level.getBlockState(near).is(BlockTags.LOGS) && seen.add(near.immutable())) {
          open.add(near.immutable());
        }
      }
    }
  }

  void build() {
    longhouse();
    store(2971, 1803);
    jetty();
    path();
    garden(2929, 1807);
    yard();
    bank();
  }

  /** A block of the longhouse, with what it holds, such as the pattern of a banner. */
  record Placed(BlockPos pos, BlockState state, @Nullable CompoundTag data) {}

  /**
   * Clears the longhouse off its floor, and gives its blocks back in the order it is built in. What
   * hangs on its walls in frames is gone.
   */
  List<Placed> takeDown() {
    List<Placed> blocks = new ArrayList<>();
    for (BlockPos pos :
        BlockPos.betweenClosed(WEST - 5, FLOOR + 1, NORTH - 2, EAST + 5, FLOOR + 18, SOUTH + 2)) {
      BlockState state = level.getBlockState(pos);
      if (!state.isAir()) {
        BlockEntity held = level.getBlockEntity(pos);
        blocks.add(
            new Placed(
                pos.immutable(),
                state,
                held == null ? null : held.saveWithFullMetadata(level.registryAccess())));
      }
    }
    // Course by course, each from one end of the hall to the other.
    blocks.sort(
        Comparator.comparingInt((Placed block) -> block.pos().getY())
            .thenComparingInt(block -> block.pos().getX() + block.pos().getZ()));
    for (Placed block : blocks.reversed()) {
      place(block.pos(), Blocks.AIR.defaultBlockState());
    }
    AABB hall = new AABB(WEST - 5, FLOOR, NORTH - 2, EAST + 6, FLOOR + 19, SOUTH + 3);
    level.getEntitiesOfClass(ItemFrame.class, hall).forEach(Entity::discard);
    run("kill @e[type=item]");
    return blocks;
  }

  void put(List<Placed> blocks) {
    for (Placed block : blocks) {
      place(block.pos(), block.state());
      if (block.data() != null) {
        level.setBlockEntity(
            BlockEntity.loadStatic(
                block.pos(), block.state(), block.data(), level.registryAccess()));
        level.sendBlockUpdated(
            block.pos(), block.state(), block.state(), Block.UPDATE_CLIENTS);
      }
    }
  }

  /** Sets a block as it is, whatever is or is not beside it yet. */
  private void place(BlockPos pos, BlockState state) {
    level.setBlock(
        pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
  }

  /** Overgrows the cut faces of the bank with moss, boulders and undergrowth. */
  private void bank() {
    for (int x = 2901; x <= 2991; x++) {
      for (int z = 1789; z <= 1823; z++) {
        int top = top(x, z);
        // Boulders come in patches, not as single blocks.
        boolean rock = Math.sin(x * 0.55 + z * 0.2) + Math.cos(z * 0.7 - x * 0.25) > 1.45;
        boolean edge = false;
        for (int y = top; y > 50 && earth(x, y, z) && exposed(x, y, z); y--) {
          set(x, y, z, rock ? stone() : "moss_block");
          edge = y == top;
        }
        BlockPos above = new BlockPos(x, top + 1, z);
        if (edge && !rock && level.getBlockState(above).isAir()) {
          int roll = random.nextInt(20);
          if (roll < 9) {
            set(x, top + 1, z, roll < 4 ? "fern" : roll < 7 ? "short_grass" : "moss_carpet");
          } else if (roll == 9) {
            set(x, top + 1, z, "sweet_berry_bush[age=3]");
          }
        }
      }
    }
  }

  private boolean earth(int x, int y, int z) {
    BlockState state = level.getBlockState(new BlockPos(x, y, z));
    return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.PODZOL);
  }

  private boolean exposed(int x, int y, int z) {
    for (Direction side : Direction.Plane.HORIZONTAL) {
      if (!level.getBlockState(new BlockPos(x, y, z).relative(side)).isSolid()) {
        return true;
      }
    }
    return false;
  }

  private void longhouse() {
    // The ground is cut back around the house so that the hill does not touch its eaves.
    for (int x = WEST - 5; x <= EAST + 3; x++) {
      for (int z = NORTH - 3; z <= SOUTH + 2; z++) {
        clear(x, FLOOR + 1, z, FLOOR + 20);
        if (top(x, z) >= FLOOR && !inside(x, z)) {
          set(x, FLOOR, z, "grass_block");
        }
      }
    }
    for (int x = WEST - 1; x <= EAST + 1; x++) {
      for (int z = NORTH - 1; z <= SOUTH + 1; z++) {
        boolean skirt = x < WEST || x > EAST || z < NORTH || z > SOUTH;
        for (int y = Math.min(top(x, z), FLOOR - 1); y <= FLOOR - (skirt ? 1 : 0); y++) {
          set(x, y, z, stone());
        }
      }
    }
    fill(WEST + 1, FLOOR, NORTH + 1, EAST - 1, FLOOR, SOUTH - 1, "spruce_planks");
    for (int z : new int[] {NORTH, SOUTH}) {
      fill(WEST, FLOOR + 1, z, EAST, FLOOR + 4, z, "stripped_spruce_log[axis=x]");
    }
    for (int x : new int[] {WEST, EAST}) {
      fill(x, FLOOR + 1, NORTH, x, FLOOR + 4, SOUTH, "stripped_spruce_log[axis=z]");
    }
    roof();
    gables();
    for (int x = WEST; x <= EAST; x += 4) {
      int post = Math.min(x, EAST);
      for (int z : new int[] {NORTH, SOUTH}) {
        fill(post, FLOOR + 1, z, post, FLOOR + 4, z, "dark_oak_log");
      }
    }
    fill(EAST, FLOOR + 1, NORTH, EAST, FLOOR + 4, NORTH, "dark_oak_log");
    fill(EAST, FLOOR + 1, SOUTH, EAST, FLOOR + 4, SOUTH, "dark_oak_log");
    windows();
    door();
    indoors();
  }

  private void roof() {
    for (int x = WEST - 2; x <= EAST + 2; x++) {
      boolean barge = x == WEST - 2 || x == EAST + 2;
      boolean vent = Math.abs(x - HEARTH) <= 1;
      String wood = barge ? "spruce" : "dark_oak";
      for (int out = 6; out >= 0; out--) {
        int y = FLOOR + ROOF[out];
        boolean steep = out < 3;
        for (int side : out == 0 ? new int[] {1} : new int[] {-1, 1}) {
          int z = RIDGE + out * side;
          if (out == 0) {
            if (!vent) {
              set(x, y, z, wood + "_planks");
              set(x, y + 1, z, wood + "_slab");
            }
            continue;
          }
          if (vent && out == 1) {
            continue;
          }
          String up = side > 0 ? "north" : "south";
          if (steep) {
            set(x, y, z, wood + "_planks");
            set(x, y + 1, z, wood + "_stairs[facing=" + up + "]");
          } else {
            set(x, y, z, wood + "_stairs[facing=" + up + "]");
          }
        }
      }
    }
    // A raised cap keeps rain off the smoke hole and lets the smoke out at its sides.
    for (int x = HEARTH - 2; x <= HEARTH + 2; x += 4) {
      for (int side = -1; side <= 1; side += 2) {
        set(x, FLOOR + 12, RIDGE + side, "dark_oak_fence");
        set(x, FLOOR + 13, RIDGE + side, "dark_oak_fence");
      }
    }
    for (int x = HEARTH - 2; x <= HEARTH + 2; x++) {
      set(x, FLOOR + 14, RIDGE + 1, "dark_oak_stairs[facing=north]");
      set(x, FLOOR + 14, RIDGE - 1, "dark_oak_stairs[facing=south]");
    }
    dragon(WEST - 3, FLOOR + 13, RIDGE, Direction.WEST);
    dragon(EAST + 3, FLOOR + 13, RIDGE, Direction.EAST);
  }

  /** A carved dragon head rising from the end of a ridge beam. */
  private void dragon(int x, int y, int z, Direction way) {
    String out = way.getName();
    String in = way.getOpposite().getName();
    int dx = way.getStepX();
    int dz = way.getStepZ();
    set(x, y - 1, z, "dark_oak_stairs[half=top,facing=" + in + "]");
    set(x, y, z, "dark_oak_planks");
    set(x + dx, y, z + dz, "dark_oak_stairs[half=top,facing=" + in + "]");
    set(x + dx, y + 1, z + dz, "dark_oak_planks");
    set(x + dx, y + 2, z + dz, "dark_oak_planks");
    set(x + 2 * dx, y + 2, z + 2 * dz, "dark_oak_stairs[facing=" + in + "]");
    set(x, y + 3, z, "dark_oak_stairs[facing=" + out + "]");
    set(x + dx, y + 3, z + dz, "dark_oak_slab");
  }

  private void gables() {
    for (int x : new int[] {WEST, EAST}) {
      for (int out = 0; out <= 4; out++) {
        for (int side = -1; side <= 1; side += 2) {
          int z = RIDGE + out * side;
          for (int y = FLOOR + 5; y < FLOOR + ROOF[out]; y++) {
            boolean post = out == 0 || out == 3;
            set(x, y, z, post ? "dark_oak_log" : "spruce_planks");
          }
        }
      }
      int face = x == WEST ? -1 : 1;
      fill(x, FLOOR + 5, NORTH, x, FLOOR + 5, SOUTH, "dark_oak_log[axis=z]");
      fill(x + face, FLOOR + 5, NORTH, x + face, FLOOR + 5, SOUTH, "dark_oak_log[axis=z]");
      fill(x, FLOOR + 8, RIDGE - 2, x, FLOOR + 8, RIDGE + 2, "dark_oak_log[axis=z]");
    }
  }

  private void windows() {
    for (int x = WEST + 4; x < EAST - 1; x += 4) {
      for (int z : new int[] {NORTH, SOUTH}) {
        String out = z == SOUTH ? "south" : "north";
        int beyond = z == SOUTH ? 1 : -1;
        fill(x + 1, FLOOR + 2, z, x + 3, FLOOR + 3, z, "air");
        set(x + 1, FLOOR + 3, z, "spruce_stairs[half=top,facing=west]");
        set(x + 3, FLOOR + 3, z, "spruce_stairs[half=top,facing=east]");
        set(x + 2, FLOOR + 3, z, "lantern[hanging=true]");
        for (int dx : new int[] {1, 2, 3}) {
          set(
              x + dx,
              FLOOR + 1,
              z + beyond,
              "spruce_trapdoor[half=top,open=false,facing=" + out + "]");
        }
      }
    }
  }

  private void door() {
    fill(WEST, FLOOR + 1, RIDGE - 1, WEST, FLOOR + 3, RIDGE + 1, "air");
    set(WEST, FLOOR + 3, RIDGE - 1, "dark_oak_stairs[half=top,facing=north]");
    set(WEST, FLOOR + 3, RIDGE + 1, "dark_oak_stairs[half=top,facing=south]");
    for (int side = -1; side <= 1; side += 2) {
      int z = RIDGE + 2 * side;
      fill(WEST, FLOOR + 1, z, WEST, FLOOR + 4, z, "dark_oak_log");
      set(WEST - 2, FLOOR + 1, z, "cobblestone_wall");
      set(WEST - 2, FLOOR + 2, z, "graveyard:fire_brazier");
      // Banners hang from the tie beam on either side of the door.
      banner(WEST - 1, FLOOR + 4, RIDGE + 3 * side, "west");
      frame(WEST - 1, FLOOR + 3, RIDGE + 4 * side, 4);
    }
    fill(WEST - 1, FLOOR, RIDGE - 2, WEST - 1, FLOOR, RIDGE + 2, "spruce_planks");
    for (int x = WEST; x <= EAST; x += 4) {
      banner(x, FLOOR + 3, SOUTH + 1, "south");
    }
  }

  private void indoors() {
    fill(HEARTH - 3, FLOOR, RIDGE - 1, HEARTH + 3, FLOOR, RIDGE + 1, "cobblestone");
    for (int x = HEARTH - 1; x <= HEARTH + 1; x++) {
      set(x, FLOOR - 1, RIDGE, "hay_block");
      set(x, FLOOR, RIDGE, "campfire[signal_fire=true]");
      set(x, FLOOR + 1, RIDGE, "air");
    }
    for (int x : new int[] {WEST + 4, HEARTH - 4, HEARTH + 4, EAST - 4}) {
      for (int side = -1; side <= 1; side += 2) {
        fill(x, FLOOR + 1, RIDGE + 3 * side, x, FLOOR + 6, RIDGE + 3 * side, "stripped_spruce_log");
        set(x, FLOOR + 4, RIDGE + 2 * side, "lantern[hanging=true]");
        set(x, FLOOR + 5, RIDGE + 2 * side, "dark_oak_slab[type=top]");
      }
      // A tie beam across each pair of posts: under it the hall counts as roofed for Rested,
      // which looks for cover at most eight blocks over the head.
      fill(x, FLOOR + 6, RIDGE - 3, x, FLOOR + 6, RIDGE + 3, "stripped_spruce_log[axis=z]");
    }
    // Benches face the fire from both sides.
    for (int x = HEARTH - 2; x <= HEARTH + 2; x++) {
      set(x, FLOOR + 1, RIDGE - 2, "spruce_stairs[facing=north]");
      set(x, FLOOR + 1, RIDGE + 2, "spruce_stairs[facing=south]");
    }
    // Beds, stores and the chieftain's banner at the far end.
    for (int side = -1; side <= 1; side += 2) {
      set(EAST - 2, FLOOR + 1, RIDGE + 3 * side, "red_bed[facing=east,part=foot]");
      set(EAST - 1, FLOOR + 1, RIDGE + 3 * side, "red_bed[facing=east,part=head]");
      set(EAST - 1, FLOOR + 1, RIDGE + side, "barrel[facing=up]");
      set(EAST - 1, FLOOR + 2, RIDGE + side, "lantern");
    }
    set(EAST - 1, FLOOR + 1, RIDGE, "chest[facing=west]");
    banner(EAST - 1, FLOOR + 3, RIDGE, "west");
    // Shields, axes and trophies on the top beam of both long walls, over the windows.
    for (int z : new int[] {NORTH + 1, SOUTH - 1}) {
      int facing = z < RIDGE ? 3 : 2;
      String skull = "skeleton_wall_skull[facing=" + (z < RIDGE ? "south" : "north") + "]";
      for (int x = WEST + 6; x < EAST - 1; x += 4) {
        if ((x - WEST) % 8 == 6) {
          frame(x, FLOOR + 4, z, facing);
        } else {
          hang(x, FLOOR + 4, z, facing, "{id:iron_axe}", 1);
        }
        set(x - 2, FLOOR + 4, z, skull);
      }
    }
  }

  /** A thatched store with crossed gable beams. */
  private void store(int x, int z) {
    int floor = Math.max(top(x, z), 69);
    for (int dx = -4; dx <= 4; dx++) {
      for (int dz = -5; dz <= 5; dz++) {
        clear(x + dx, floor + 1, z + dz, floor + 14);
        if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {
          for (int y = Math.min(top(x + dx, z + dz), floor); y <= floor; y++) {
            set(x + dx, y, z + dz, stone());
          }
        }
      }
    }
    // Its ridge runs north to south, across the longhouse's.
    fill(x - 3, floor + 1, z - 3, x + 3, floor + 3, z + 3, "stripped_spruce_log");
    fill(x - 2, floor + 1, z - 2, x + 2, floor + 3, z + 2, "air");
    for (int dx = -3; dx <= 3; dx += 6) {
      for (int dz = -3; dz <= 3; dz += 6) {
        fill(x + dx, floor + 1, z + dz, x + dx, floor + 3, z + dz, "dark_oak_log");
      }
    }
    int[] roof = {8, 7, 5, 4, 3};
    for (int dz = -4; dz <= 4; dz++) {
      for (int out = 0; out <= 4; out++) {
        for (int side = -1; side <= 1; side += 2) {
          int y = floor + roof[out];
          set(x + out * side, y, z + dz, "hay_block");
          if (out == 1) {
            set(x + out * side, y - 1, z + dz, "hay_block");
          }
          if (Math.abs(dz) == 3 && out < 3) {
            for (int wall = floor + 4; wall < y; wall++) {
              set(x + out * side, wall, z + dz, "spruce_planks");
            }
          }
        }
      }
    }
    for (int end = -5; end <= 5; end += 10) {
      for (int out = 0; out <= 4; out++) {
        for (int side = -1; side <= 1; side += 2) {
          String up = side > 0 ? "west" : "east";
          set(
              x + out * side,
              floor + roof[out],
              z + end,
              out == 0 ? "dark_oak_planks" : "dark_oak_stairs[facing=" + up + "]");
          if (out == 1) {
            set(x + side, floor + 6, z + end, "dark_oak_planks");
          }
        }
      }
      set(x - 1, floor + 9, z + end, "dark_oak_stairs[facing=west]");
      set(x + 1, floor + 9, z + end, "dark_oak_stairs[facing=east]");
      set(x - 2, floor + 10, z + end, "dark_oak_slab");
      set(x + 2, floor + 10, z + end, "dark_oak_slab");
    }
    set(x - 3, floor + 1, z, "spruce_door[facing=west,half=lower]");
    set(x - 3, floor + 2, z, "spruce_door[facing=west,half=upper]");
    set(x, floor + 1, z + 4, "barrel[facing=up]");
    set(x + 1, floor + 1, z + 4, "farmersdelight:cabbage_crate");
    set(x + 1, floor + 2, z + 3, "lantern");
    set(x - 1, floor + 2, z + 3, "lantern");
    set(x, floor + 2, z + 3, "spruce_fence");
  }

  private void jetty() {
    for (int z = JETTY_END; z >= 1811; z--) {
      for (int dx = -1; dx <= 1; dx++) {
        if (top(JETTY + dx, z) > DECK) {
          continue;
        }
        clear(JETTY + dx, DECK + 1, z, DECK + 4);
        set(JETTY + dx, DECK, z, dx == 0 ? "spruce_planks" : "spruce_slab[type=top]");
      }
      if (Math.floorMod(z - JETTY_END, 5) == 0 && top(JETTY, z) <= DECK) {
        for (int side = -2; side <= 2; side += 4) {
          for (int y = floorOfWater(JETTY + side, z); y <= DECK + 1; y++) {
            set(JETTY + side, y, z, "spruce_log");
          }
        }
      }
    }
    set(JETTY - 2, DECK + 2, JETTY_END, "graveyard:fire_brazier");
    set(JETTY + 2, DECK + 2, JETTY_END, "graveyard:fire_brazier");
    set(JETTY - 2, DECK + 2, JETTY_END - 10, "lantern");
    set(JETTY + 2, DECK + 2, JETTY_END - 15, "lantern");
    set(JETTY + 2, DECK + 2, JETTY_END - 5, "shippy-ships:bollard");
    set(JETTY + 2, DECK + 2, JETTY_END - 10, "shippy-ships:bollard");
    set(JETTY - 1, DECK + 1, JETTY_END - 12, "barrel[facing=up]");
    set(JETTY - 1, DECK + 1, JETTY_END - 13, "barrel[facing=south]");
    set(JETTY - 1, DECK + 2, JETTY_END - 13, "barrel[facing=up]");
    set(JETTY + 1, DECK + 1, JETTY_END - 17, "chest[facing=west]");
  }

  /** A trodden path from the jetty up the bank to the door. */
  private void path() {
    double[][] way = {
      {JETTY, DECK, 1813}, {2951, 66, 1810}, {2943, 69, 1809}, {2937, 71, 1806},
      {2935, FLOOR, 1801}, {WEST - 2, FLOOR, RIDGE},
    };
    for (int leg = 1; leg < way.length; leg++) {
      double[] from = way[leg - 1];
      double[] to = way[leg];
      double length = Math.hypot(to[0] - from[0], to[2] - from[2]);
      for (double t = 0; t <= 1; t += 0.5 / length) {
        double cx = from[0] + (to[0] - from[0]) * t;
        double cz = from[2] + (to[2] - from[2]) * t;
        int y = (int) Math.round(from[1] + (to[1] - from[1]) * t);
        for (int dx = -1; dx <= 1; dx++) {
          for (int dz = -1; dz <= 1; dz++) {
            int x = (int) Math.round(cx + dx * 0.8);
            int z = (int) Math.round(cz + dz * 0.8);
            if (z <= SOUTH + 1 && x >= WEST - 1) {
              continue;
            }
            for (int fill = Math.min(top(x, z), y); fill < y; fill++) {
              set(x, fill, z, stone());
            }
            clear(x, y + 1, z, y + 6);
            set(x, y, z, pathBlock());
          }
        }
      }
    }
    for (int[] torch : new int[][] {{2952, 1808}, {2944, 1812}, {2934, 1808}, {2932, 1799}}) {
      int y = top(torch[0], torch[1]);
      set(torch[0], y + 1, torch[1], "spruce_fence");
      set(torch[0], y + 2, torch[1], "spruce_fence");
      set(torch[0], y + 3, torch[1], "torch");
    }
  }

  private void garden(int west, int north) {
    int y = top(west + 3, north + 3);
    for (int x = west; x <= west + 7; x++) {
      for (int z = north; z <= north + 6; z++) {
        boolean edge = x == west || x == west + 7 || z == north || z == north + 6;
        for (int fill = Math.min(top(x, z), y); fill < y; fill++) {
          set(x, fill, z, stone());
        }
        clear(x, y + 1, z, y + 8);
        if (edge) {
          set(x, y, z, "grass_block");
          set(x, y + 1, z, "spruce_fence");
        } else if (z == north + 3) {
          set(x, y, z, "water");
        } else {
          set(x, y, z, "farmland[moisture=7]");
          // Wheat and carrots set here are gone by the time the shot is taken; cabbages and berries stay.
          set(x, y + 1, z, x > west + 3 ? "farmersdelight:cabbages[age=7]" : "sweet_berry_bush[age=3]");
        }
      }
    }
    set(west + 7, y + 1, north + 3, "spruce_fence_gate[facing=east]");
  }

  /** Levels the ground before the door to the longhouse's floor, from a corner to the wall. */
  private void level(int west, int north) {
    for (int x = west; x < WEST - 1; x++) {
      for (int z = north; z <= RIDGE + 3; z++) {
        clear(x, FLOOR + 1, z, FLOOR + 12);
        for (int y = Math.min(top(x, z), FLOOR - 1); y < FLOOR; y++) {
          set(x, y, z, stone());
        }
        set(x, FLOOR, z, "grass_block");
      }
    }
  }

  /** A yard before the door, paved from the door to a portal. */
  void portalYard(int portalX, int portalZ) {
    level(portalX - 8, portalZ - 4);
    for (int x = portalX - 8; x < WEST - 1; x++) {
      for (int z = portalZ - 4; z <= RIDGE + 3; z++) {
        if (Math.abs(z - portalZ) <= 2 && Math.abs(x - portalX) <= 2
            || Math.abs(z - RIDGE) <= 1 && x >= portalX - 4
            || Math.abs(x - portalX + 3) <= 1 && z >= portalZ - 1 && z <= RIDGE + 1) {
          set(x, FLOOR, z, pathBlock());
        }
      }
    }
    for (int side = -1; side <= 1; side += 2) {
      int z = portalZ + 3 * side;
      set(portalX, FLOOR + 1, z, "spruce_fence");
      set(portalX, FLOOR + 2, z, "lantern");
      set(portalX + 1, FLOOR + 1, z, "fern");
      set(portalX - 1, FLOOR + 1, z + side, "short_grass");
    }
  }

  /** An open-fronted smithy in the yard before the door, its gable to the south and its forge at the back. */
  void smithy() {
    int west = SMITHY;
    int east = SMITHY + 8;
    int middle = SMITHY + 4;
    int back = SMITHY_BACK;
    int front = back + 5;
    level(west - 4, back - 2);
    for (int x = west; x < WEST - 1; x++) {
      for (int z = back; z <= RIDGE + 1; z++) {
        if (x <= east && z <= front) {
          set(x, FLOOR, z, stone());
        } else if (Math.abs(x - middle) <= 1 || x > middle && z >= RIDGE - 1) {
          set(x, FLOOR, z, pathBlock());
        }
      }
    }
    fill(west, FLOOR + 1, back, east, FLOOR + 1, back, "cobblestone");
    fill(west, FLOOR + 2, back, east, FLOOR + 4, back, "stripped_spruce_log[axis=x]");
    for (int x : new int[] {west, east}) {
      fill(x, FLOOR + 1, back + 1, x, FLOOR + 1, front - 1, "spruce_fence");
      fill(x, FLOOR + 4, back, x, FLOOR + 4, front + 1, "dark_oak_log[axis=z]");
      for (int z : new int[] {back, front}) {
        fill(x, FLOOR + 1, z, x, FLOOR + 3, z, "dark_oak_log");
      }
      banner(x, FLOOR + 3, front + 1, "south");
      set(x, FLOOR + 1, front + 2, "cobblestone_wall");
      set(x, FLOOR + 2, front + 2, "graveyard:fire_brazier");
    }
    for (int z : new int[] {back + 3, front}) {
      fill(west, FLOOR + 4, z, east, FLOOR + 4, z, "dark_oak_log[axis=x]");
    }
    int[] roof = {10, 8, 7, 6, 5, 4};
    for (int z = back - 1; z <= front + 2; z++) {
      String wood = z < back || z > front + 1 ? "spruce" : "dark_oak";
      for (int out = 1; out < roof.length; out++) {
        for (int side = -1; side <= 1; side += 2) {
          int x = middle + out * side;
          String up = side > 0 ? "west" : "east";
          if (z == back || z == front) {
            String wall = out == 2 ? "dark_oak_log" : "spruce_planks";
            for (int y = FLOOR + 5; y < FLOOR + roof[out]; y++) {
              set(x, y, z, wall);
            }
          }
          if (out == 1) {
            set(x, FLOOR + 8, z, wood + "_planks");
            set(x, FLOOR + 9, z, wood + "_stairs[facing=" + up + "]");
          } else {
            set(x, FLOOR + roof[out], z, wood + "_stairs[facing=" + up + "]");
          }
        }
      }
      if (z == back || z == front) {
        fill(middle, FLOOR + 5, z, middle, FLOOR + 9, z, "dark_oak_log");
      }
      set(middle, FLOOR + 10, z, wood + "_planks");
      set(middle, FLOOR + 11, z, wood + "_slab");
    }
    dragon(middle, FLOOR + 11, front + 3, Direction.SOUTH);
    // The flue runs up the back wall and through the roof.
    for (int y = FLOOR + 1; y <= FLOOR + 12; y++) {
      set(middle, y, back, stone());
    }
    set(middle, FLOOR + 13, back, "campfire");
    for (Direction side : Direction.Plane.HORIZONTAL) {
      set(
          middle + side.getStepX(),
          FLOOR + 13,
          back + side.getStepZ(),
          "spruce_trapdoor[open=true,facing=" + side.getName() + "]");
    }

    set(middle, FLOOR + 1, back + 1, "mineheim_smithy:forge[facing=south]");
    set(middle + 2, FLOOR + 1, back + 2, "anvil[facing=east]");
    set(west + 1, FLOOR + 1, back + 1, "grindstone[face=floor,facing=south]");
    set(west + 1, FLOOR + 1, back + 3, "water_cauldron[level=3]");
    set(east - 1, FLOOR + 1, back + 1, "barrel[facing=up]");
    set(east - 1, FLOOR + 1, back + 2, "barrel[facing=west]");
    set(east - 1, FLOOR + 2, back + 1, "lantern");
    for (int side = -1; side <= 1; side += 2) {
      set(middle + 2 * side, FLOOR + 3, back + 3, "lantern[hanging=true]");
      frame(middle + 2 * side, FLOOR + 4, front + 1, 3);
      hang(middle + side, FLOOR + 3, back + 1, 3, side < 0 ? "{id:iron_sword}" : "{id:iron_axe}", 7);
    }
    hang(middle + 2, FLOOR + 3, back + 1, 3, "{id:iron_pickaxe}", 0);
    // The smith, turned to the forge with his shield arm away from the front.
    raider(middle - 1.4, FLOOR + 1, back + 2.4, -100, "iron", "iron_axe");
  }

  /** Firewood along the south wall and drying racks by the shore. */
  private void yard() {
    for (int x = 2958; x <= 2961; x++) {
      int y = top(x, SOUTH + 3);
      set(x, y + 1, SOUTH + 3, "spruce_log[axis=z]");
      if (x % 2 == 0) {
        set(x, y + 2, SOUTH + 3, "spruce_log[axis=z]");
      }
    }
    int block = top(2964, SOUTH + 5);
    set(2964, block + 1, SOUTH + 5, "firewood:chopping_block");
    set(2966, top(2966, SOUTH + 4) + 1, SOUTH + 4, "firewood:firewood_pile");
    for (int x = 2961; x <= 2969; x += 8) {
      int y = Math.max(top(x, 1813), top(x + 4, 1813));
      for (int post = 0; post <= 4; post += 4) {
        for (int up = top(x + post, 1813) + 1; up <= y + 3; up++) {
          set(x + post, up, 1813, "spruce_fence");
        }
      }
      fill(x, y + 3, 1813, x + 4, y + 3, 1813, "spruce_fence");
      for (int hide = 1; hide <= 3; hide++) {
        set(x + hide, y + 2, 1813, hide == 2 ? "brown_wool" : "farmersdelight:rope");
      }
    }
  }

  /** Raiders by the hearth, on the jetty and at the door, standing still. */
  void raiders() {
    // Two of the crew by the hearth, facing down the hall.
    raider(HEARTH + 3.5, FLOOR + 1, RIDGE - 0.5, 90, "iron", "iron_axe");
    raider(HEARTH + 3.5, FLOOR + 1, RIDGE + 2.5, 90, "chainmail", "iron_axe");
    raider(JETTY + 0.4, DECK + 1, 1831.5, 150, "iron", "diamond_axe");
    raider(JETTY - 0.3, DECK + 1, 1828.5, -20, "chainmail", "iron_axe");
    raider(WEST - 3.5, FLOOR + 1, RIDGE + 1.5, 60, "iron", "iron_axe");
  }

  void raider(double x, double y, double z, float yaw, String metal, String weapon) {
    run(
        "summon mannequin %s %s %s {immovable:1b,hide_description:1b,Rotation:[%sf,0f],Tags:[raider],equipment:{head:{id:%s_helmet},chest:{id:\"frostiful:fur_padded_chainmail_chestplate\"},legs:{id:\"frostiful:fur_padded_chainmail_leggings\"},feet:{id:\"frostiful:fur_padded_chainmail_boots\"},mainhand:{id:%s},offhand:{id:shield,components:{base_color:red,banner_patterns:[{pattern:half_vertical,color:black},{pattern:cross,color:white}]}}}}"
            .formatted(x, y, z, yaw, metal, weapon));
  }

  private void banner(int x, int y, int z, String facing) {
    set(
        x,
        y,
        z,
        "red_wall_banner[facing="
            + facing
            + "]{patterns:[{pattern:\"minecraft:border\",color:black},{pattern:\"minecraft:rhombus\",color:white},{pattern:\"minecraft:straight_cross\",color:black}]}");
  }

  /** A painted shield in an invisible frame. */
  private void frame(int x, int y, int z, int facing) {
    hang(
        x,
        y,
        z,
        facing,
        "{id:shield,components:{base_color:%s,banner_patterns:[{pattern:cross,color:black}]}}"
            .formatted(random.nextBoolean() ? "red" : "white"),
        0);
  }

  private void hang(int x, int y, int z, int facing, String item, int rotation) {
    run(
        "summon item_frame %d %d %d {Invisible:1b,Facing:%db,ItemRotation:%db,Item:%s}"
            .formatted(x, y, z, facing, rotation, item));
  }

  private String stone() {
    int roll = random.nextInt(10);
    return roll < 5 ? "cobblestone" : roll < 8 ? "mossy_cobblestone" : "stone";
  }

  private String pathBlock() {
    int roll = random.nextInt(10);
    return roll < 5 ? "mossy_cobblestone" : roll < 8 ? "cobblestone" : "gravel";
  }

  private boolean inside(int x, int z) {
    return x >= WEST && x <= EAST && z >= NORTH && z <= SOUTH;
  }

  private int top(int x, int z) {
    for (int y = 100; y > 40; y--) {
      BlockState state = level.getBlockState(new BlockPos(x, y, z));
      if (!state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES)
          && !state.is(BlockTags.FLOWERS) && state.isSolid()) {
        return y;
      }
    }
    return 40;
  }

  private int floorOfWater(int x, int z) {
    return level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
  }

  private void clear(int x, int from, int z, int to) {
    for (int y = to; y >= from; y--) {
      level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }

  private void set(int x, int y, int z, String block) {
    run("setblock " + x + " " + y + " " + z + " " + block);
  }

  private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
    run(
        "fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + block);
  }

  private void run(String command) {
    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
  }
}
