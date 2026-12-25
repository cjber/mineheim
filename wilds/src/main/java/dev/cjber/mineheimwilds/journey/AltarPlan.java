package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Tier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The blocks of one altar around the offering stone in the middle. The open side of the ring faces
 * south and the likeness of the boss stands at the north. No tier uses a block that gives an ore's
 * metal, which would be a way round the pickaxes.
 */
final class AltarPlan {
  static final int RADIUS = 7;
  static final int HEIGHT = 11;

  /** How far the offering stone stands above the ground, on its step. */
  static final int STONE = 1;

  /** How many stones the ring is divided into. The south one is left out as the way in. */
  private static final int STONES = 9;

  private static final int RING = 6;

  private final Tier tier;
  private final RandomSource random;
  private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
  private final List<BlockPos> ground = new ArrayList<>();

  private AltarPlan(Tier tier, long seed) {
    this.tier = tier;
    this.random = RandomSource.create(seed);
  }

  static AltarPlan of(Tier tier, long seed) {
    AltarPlan plan = new AltarPlan(tier, seed);
    switch (tier) {
      case MEADOWS -> plan.meadows();
      case BLACK_FOREST -> plan.blackForest();
      case SWAMP -> plan.swamp();
      case MOUNTAINS -> plan.mountains();
      case PLAINS -> plan.plains();
    }
    plan.put(
        0, STONE, 0, Journey.OFFERING_STONE.defaultBlockState().setValue(OfferingStone.TIER, tier));
    return plan;
  }

  /** Every block to place. Those at y -1 are the floor. */
  Map<BlockPos, BlockState> blocks() {
    return blocks;
  }

  /** The columns of the ring, to be cleared above and held up below. */
  List<BlockPos> ground() {
    return ground;
  }

  /** What fills a drop under the ring. */
  BlockState footing() {
    return switch (tier) {
      case MEADOWS -> Blocks.COBBLESTONE.defaultBlockState();
      case BLACK_FOREST -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
      case SWAMP -> Blocks.PACKED_MUD.defaultBlockState();
      case MOUNTAINS -> Blocks.STONE.defaultBlockState();
      case PLAINS -> Blocks.BLACKSTONE.defaultBlockState();
    };
  }

  private void meadows() {
    floor(Blocks.DIRT_PATH, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE);
    step(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE_SLAB);
    Block[] rock = {Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.STONE, Blocks.ANDESITE};
    for (BlockPos foot : ring()) {
      standingStone(foot, 3 + random.nextInt(2), rock, Blocks.MOSSY_COBBLESTONE_SLAB);
    }
    BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();
    BlockState across = bone.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    box(-1, 0, -7, 1, 1, -6, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
    put(0, 1, -6, rune());
    box(0, 2, -6, 0, 3, -6, bone);
    box(0, 2, -5, 0, 2, -5, bone);
    box(-1, 4, -6, 1, 5, -6, bone);
    for (int side : new int[] {-1, 1}) {
      put(side, 4, -6, Blocks.BLACK_CONCRETE.defaultBlockState());
      box(2 * side, 6, -6, 4 * side, 6, -6, across);
      put(side, 6, -6, across);
      box(2 * side, 7, -6, 2 * side, 8, -6, bone);
      box(4 * side, 7, -6, 4 * side, 9, -6, bone);
      put(5 * side, 8, -6, across);
      put(5 * side, 9, -6, bone);
      put(3 * side, 9, -6, across);
      put(3 * side, 10, -6, bone);
    }
  }

  private void blackForest() {
    // Not podzol, which trees would grow on in the middle of the ring.
    floor(Blocks.PACKED_MUD, Blocks.COBBLED_DEEPSLATE, Blocks.MOSSY_COBBLESTONE);
    step(Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_SLAB);
    BlockState wood = Blocks.DARK_OAK_WOOD.defaultBlockState();
    Block[] rock = {Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE, Blocks.MOSSY_COBBLESTONE};
    for (BlockPos foot : ring()) {
      standingStone(foot, 2 + random.nextInt(3), rock, Blocks.COBBLED_DEEPSLATE_SLAB);
      // A root creeps from each stone towards the offering.
      BlockPos inward = towardsMiddle(foot);
      put(inward.getX(), 0, inward.getZ(), wood);
    }
    box(-2, 0, -7, 2, 6, -6, wood);
    box(-1, 0, -6, 1, 1, -6, Blocks.AIR.defaultBlockState());
    box(-1, 0, -7, 1, 1, -7, Blocks.BLACK_CONCRETE.defaultBlockState());
    for (int side : new int[] {-1, 1}) {
      put(side, 3, -6, Blocks.SHROOMLIGHT.defaultBlockState());
      box(3 * side, 0, -6, 3 * side, 2, -6, wood);
      put(3 * side, 0, -5, wood);
      put(2 * side, 0, -5, wood);
      box(3 * side, 5, -6, 3 * side, 7, -6, wood);
      put(4 * side, 7, -6, wood);
      put(4 * side, 8, -6, wood);
      put(side, 7, -6, wood);
    }
    put(0, 3, -5, wood);
    put(0, 2, -5, wood);
    put(-1, 7, -7, Blocks.DARK_OAK_LEAVES.defaultBlockState());
    put(0, 7, -7, Blocks.DARK_OAK_LEAVES.defaultBlockState());
    put(1, 7, -7, Blocks.DARK_OAK_LEAVES.defaultBlockState());
  }

  private void swamp() {
    floor(Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.MOSSY_COBBLESTONE);
    step(Blocks.MUD_BRICKS, Blocks.MUD_BRICK_SLAB);
    Block[] rock = {Blocks.MUD_BRICKS, Blocks.MUD_BRICKS, Blocks.PACKED_MUD};
    int stone = 0;
    for (BlockPos foot : ring()) {
      int top = standingStone(foot, 2 + random.nextInt(2), rock, null);
      put(
          foot.getX(),
          top,
          foot.getZ(),
          stone++ % 2 == 0
              ? Blocks.VERDANT_FROGLIGHT.defaultBlockState()
              : Blocks.MUD_BRICK_SLAB.defaultBlockState());
    }
    BlockState skin = Blocks.GREEN_TERRACOTTA.defaultBlockState();
    BlockState wart = Blocks.MOSS_BLOCK.defaultBlockState();
    BlockState gold = Blocks.HONEYCOMB_BLOCK.defaultBlockState();
    box(-4, 0, -7, 4, 4, -6, skin);
    box(-3, 0, -5, 3, 1, -5, skin);
    box(-3, 2, -6, 3, 2, -6, Blocks.BLACK_CONCRETE.defaultBlockState());
    box(-2, 0, -5, 2, 0, -5, Blocks.LIME_TERRACOTTA.defaultBlockState());
    for (int side : new int[] {-1, 1}) {
      box(3 * side, 5, -7, 4 * side, 6, -7, skin);
      box(3 * side, 6, -6, 4 * side, 6, -6, skin);
      box(3 * side, 5, -6, 4 * side, 5, -6, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
      put(4 * side, 3, -6, wart);
      put(4 * side, 1, -7, wart);
      put(2 * side, 4, -6, wart);
      put(side, 6, -7, spike(Direction.UP));
    }
    box(-1, 5, -7, 1, 5, -7, gold);
    put(0, 6, -7, gold);
    put(0, 7, -7, spike(Direction.UP));
  }

  private void mountains() {
    floor(Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.ANDESITE);
    step(Blocks.STONE, Blocks.STONE_SLAB);
    for (BlockPos foot : ring()) {
      fang(foot, 4 + random.nextInt(3));
    }
    BlockState fur = Blocks.SNOW_BLOCK.defaultBlockState();
    BlockState shade = Blocks.CALCITE.defaultBlockState();
    box(-2, 0, -7, 2, 6, -6, fur);
    box(-3, 1, -7, -3, 4, -7, shade);
    box(3, 1, -7, 3, 4, -7, shade);
    box(-1, 3, -5, 1, 3, -4, shade);
    box(-1, 0, -5, 1, 0, -4, shade);
    box(-1, 1, -6, 1, 2, -6, Blocks.BLACK_CONCRETE.defaultBlockState());
    put(0, 3, -4, Blocks.BLACK_CONCRETE.defaultBlockState());
    for (int side : new int[] {-1, 1}) {
      put(side, 5, -6, Blocks.SEA_LANTERN.defaultBlockState());
      put(2 * side, 7, -6, fur);
      put(2 * side, 7, -7, fur);
      put(2 * side, 8, -7, shade);
      put(side, 2, -4, spike(Direction.DOWN));
      put(side, 1, -4, spike(Direction.UP));
    }
    put(-3, 0, -3, Blocks.SOUL_CAMPFIRE.defaultBlockState());
    put(3, 0, -3, Blocks.SOUL_CAMPFIRE.defaultBlockState());
  }

  private void plains() {
    floor(Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS);
    step(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_SLAB);
    Block[] rock = {Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE};
    int stone = 0;
    for (BlockPos foot : ring()) {
      int top = standingStone(foot, 3 + random.nextInt(3), rock, null);
      put(
          foot.getX(),
          top,
          foot.getZ(),
          stone++ % 2 == 0
              ? Blocks.CAMPFIRE.defaultBlockState()
              : Blocks.BLACKSTONE_SLAB.defaultBlockState());
    }
    BlockState steel = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    BlockState hilt = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    box(-2, 0, -7, 2, 0, -5, Blocks.BLACKSTONE.defaultBlockState());
    box(-1, 0, -6, -1, 6, -6, steel);
    box(1, 0, -6, 1, 6, -6, steel);
    box(0, 0, -6, 0, 6, -6, Blocks.MAGMA_BLOCK.defaultBlockState());
    box(-3, 7, -6, 3, 7, -6, hilt);
    put(-3, 6, -6, hilt);
    put(3, 6, -6, hilt);
    box(0, 8, -6, 0, 9, -6, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
    put(0, 10, -6, Blocks.SHROOMLIGHT.defaultBlockState());
  }

  /** Paving under the ring and round the middle, with softer ground between them. */
  private void floor(Block soft, Block... paving) {
    for (int x = -RADIUS; x <= RADIUS; x++) {
      for (int z = -RADIUS; z <= RADIUS; z++) {
        double distance = Math.sqrt(x * x + z * z);
        // A ragged edge: some of the outermost ground is left as it was.
        if (distance > RADIUS + 0.4 || distance > RING && random.nextInt(3) == 0) {
          continue;
        }
        ground.add(new BlockPos(x, 0, z));
        boolean paved = distance < 2.5 || distance > 5;
        // One block in six belongs to the other part, so the edges look worn.
        Block block =
            paved == (random.nextInt(6) > 0) ? paving[random.nextInt(paving.length)] : soft;
        put(x, -1, z, block.defaultBlockState());
      }
    }
  }

  /** The step that lifts the offering stone. */
  private void step(Block block, Block slab) {
    box(-1, 0, -1, 1, 0, 1, slab.defaultBlockState());
    put(0, 0, 0, block.defaultBlockState());
  }

  /** The feet of the ring's stones, without the way in and the place of the likeness. */
  private static List<BlockPos> ring() {
    List<BlockPos> feet = new ArrayList<>();
    for (int i = 1; i < STONES; i++) {
      double angle = 2 * Math.PI * i / STONES;
      int x = (int) Math.round(Math.sin(angle) * RING);
      int z = (int) Math.round(Math.cos(angle) * RING);
      if (z > -RING + 1) {
        feet.add(new BlockPos(x, 0, z));
      }
    }
    return feet;
  }

  private static BlockPos towardsMiddle(BlockPos foot) {
    return Math.abs(foot.getX()) > Math.abs(foot.getZ())
        ? foot.offset(-Integer.signum(foot.getX()), 0, 0)
        : foot.offset(0, 0, -Integer.signum(foot.getZ()));
  }

  /** A pillar with a rune at eye height. Returns the height just above it. */
  private int standingStone(BlockPos foot, int height, Block[] rock, Block capSlab) {
    for (int y = 0; y < height; y++) {
      put(
          foot.getX(),
          y,
          foot.getZ(),
          y == 1 ? rune() : rock[random.nextInt(rock.length)].defaultBlockState());
    }
    if (capSlab != null) {
      put(
          foot.getX(),
          height,
          foot.getZ(),
          capSlab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
    }
    return height;
  }

  /** A tooth of ice that leans in over the ring. */
  private void fang(BlockPos foot, int height) {
    BlockPos tip = towardsMiddle(foot);
    int bend = height - 2;
    for (int y = 0; y <= bend; y++) {
      BlockState ice =
          y == 0
              ? Blocks.STONE.defaultBlockState()
              : y == 1 ? rune() : Blocks.PACKED_ICE.defaultBlockState();
      put(foot.getX(), y, foot.getZ(), ice);
    }
    for (int y = bend; y < height; y++) {
      put(tip.getX(), y, tip.getZ(), Blocks.BLUE_ICE.defaultBlockState());
    }
  }

  private BlockState rune() {
    return Journey.RUNESTONE.defaultBlockState().setValue(OfferingStone.TIER, tier);
  }

  private static BlockState spike(Direction direction) {
    return Blocks.POINTED_DRIPSTONE
        .defaultBlockState()
        .setValue(PointedDripstoneBlock.TIP_DIRECTION, direction)
        .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
  }

  private void box(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
    for (BlockPos pos :
        BlockPos.betweenClosed(new BlockPos(x1, y1, z1), new BlockPos(x2, y2, z2))) {
      blocks.put(pos.immutable(), state);
    }
  }

  private void put(int x, int y, int z, BlockState state) {
    blocks.put(new BlockPos(x, y, z), state);
  }
}
