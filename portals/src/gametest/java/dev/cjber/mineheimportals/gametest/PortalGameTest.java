package dev.cjber.mineheimportals.gametest;

import dev.cjber.mineheimportals.MineheimPortals;
import dev.cjber.mineheimportals.PortalColumn;
import dev.cjber.mineheimportals.PortalNetwork;
import dev.cjber.mineheimportals.WoodenPortalBlock;
import dev.cjber.mineheimportals.WoodenPortalBlockEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Real blocks in a real world: placement, drops, links, travel and the metal rule. */
public final class PortalGameTest {
  private static final BlockPos A = new BlockPos(2, 2, 1);
  private static final BlockPos B = new BlockPos(2, 2, 4);

  private static void floor(GameTestHelper helper) {
    for (int x = 0; x < 8; x++) {
      for (int z = 0; z < 8; z++) {
        helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
      }
    }
  }

  private static ItemStack place(GameTestHelper helper, BlockPos bottom, Direction facing) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    player.setYRot(facing.getOpposite().toYRot());
    ItemStack stack = new ItemStack(MineheimPortals.WOODEN_PORTAL_ITEM);
    BlockPos absolute = helper.absolutePos(bottom);
    BlockHitResult hit =
        new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
    BlockPlaceContext context =
        new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
    stack.useOn(context);
    return stack;
  }

  private static PortalNetwork.Key key(GameTestHelper helper, BlockPos bottom, Direction facing) {
    return new PortalNetwork.Key(
        GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(bottom)), facing);
  }

  private static void name(GameTestHelper helper, BlockPos bottom, Direction facing, String name) {
    ServerLevel level = helper.getLevel();
    BlockPos absolute = helper.absolutePos(bottom);
    PortalNetwork network = PortalNetwork.get(level);
    network.rename(key(helper, bottom, facing), name);
    if (level.getBlockEntity(absolute) instanceof WoodenPortalBlockEntity entity) {
      entity.setName(PortalNetwork.cleanName(name));
      BlockState state = level.getBlockState(absolute);
      level.sendBlockUpdated(absolute, state, state, Block.UPDATE_ALL);
    }
    network.syncLoaded(level.getServer());
  }

  private static void placeNamed(
      GameTestHelper helper, BlockPos bottom, Direction facing, String name) {
    place(helper, bottom, facing);
    name(helper, bottom, facing, name);
  }

  private static void removePortal(GameTestHelper helper, BlockPos bottom, Direction facing) {
    ServerLevel level = helper.getLevel();
    BlockPos absolute = helper.absolutePos(bottom);
    if (level.getBlockState(absolute).is(MineheimPortals.WOODEN_PORTAL)) {
      level.setBlock(absolute, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }
  }

  private static AABB area(GameTestHelper helper) {
    BlockPos origin = helper.absolutePos(BlockPos.ZERO);
    return new AABB(
        origin.getX() - 2.0,
        origin.getY() - 2.0,
        origin.getZ() - 2.0,
        origin.getX() + 10.0,
        origin.getY() + 9.0,
        origin.getZ() + 10.0);
  }

  private static void clearItems(GameTestHelper helper) {
    for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper))) {
      entity.discard();
    }
  }

  private static int countPortalItems(GameTestHelper helper) {
    int count = 0;
    for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper))) {
      if (entity.getItem().is(MineheimPortals.WOODEN_PORTAL_ITEM)) {
        count += entity.getItem().getCount();
      }
    }
    return count;
  }

  private static void assertLinked(
      GameTestHelper helper, BlockPos bottom, Direction facing, boolean linked) {
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos absolute = helper.absolutePos(WoodenPortalBlock.cell(facing, bottom, column, row));
        BlockState state = helper.getLevel().getBlockState(absolute);
        helper.assertTrue(
            state.is(MineheimPortals.WOODEN_PORTAL),
            "missing portal part " + column + " row " + row + " at " + absolute);
        helper.assertTrue(
            state.getValue(WoodenPortalBlock.LINKED) == linked,
            "linked should be " + linked + " at " + absolute);
        if (column == PortalColumn.MIDDLE && row == 1) {
          helper.assertTrue(
              state.getLightEmission() == (linked ? 11 : 0),
              "light should be " + (linked ? 11 : 0) + " at " + absolute);
        }
      }
    }
  }

  private static void assertRemoved(GameTestHelper helper, BlockPos bottom, Direction facing) {
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos absolute = helper.absolutePos(WoodenPortalBlock.cell(facing, bottom, column, row));
        helper.assertTrue(
            helper.getLevel().getBlockState(absolute).isAir(),
            "portal part still standing at " + absolute);
      }
    }
  }

  private static PortalNetwork.Key triggerKey(
      GameTestHelper helper, BlockPos bottom, Direction facing) {
    return key(helper, bottom, facing);
  }

  private static void enter(GameTestHelper helper, Player player, BlockPos bottom) {
    BlockPos absolute = helper.absolutePos(bottom);
    Vec3 at = new Vec3(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5);
    player.setPos(at);
    player.applyEffectsFromBlocks(at, at);
    player.tick();
  }

  private static boolean near(Vec3 actual, Vec3 expected) {
    return actual.distanceToSqr(expected) < 0.01;
  }

  private static String unique(GameTestHelper helper, String base) {
    String suffix =
        Long.toUnsignedString(helper.absolutePos(BlockPos.ZERO).asLong() & 0xFFFFFFFFL, 36);
    int room = PortalNetwork.MAX_NAME_LENGTH - suffix.length() - 1;
    String prefix = base.length() > room ? base.substring(0, Math.max(room, 0)) : base;
    return prefix + "-" + suffix;
  }

  @GameTest
  public void placementRaisesNinePartsAndFailsInBlockedSpace(GameTestHelper helper) {
    floor(helper);
    ItemStack placed = place(helper, A, Direction.NORTH);
    helper.assertTrue(placed.isEmpty(), "placing uses the portal item");
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos absolute =
            helper.absolutePos(WoodenPortalBlock.cell(Direction.NORTH, A, column, row));
        BlockState state = helper.getLevel().getBlockState(absolute);
        helper.assertTrue(state.is(MineheimPortals.WOODEN_PORTAL), "part placed at " + absolute);
        helper.assertTrue(
            state.getValue(WoodenPortalBlock.COLUMN) == column, "column at " + absolute);
        helper.assertTrue(state.getValue(WoodenPortalBlock.ROW) == row, "row at " + absolute);
        helper.assertTrue(
            state.getValue(WoodenPortalBlock.FACING) == Direction.NORTH, "facing at " + absolute);
        if (column == PortalColumn.MIDDLE && row == 0) {
          helper.assertTrue(
              helper.getLevel().getBlockEntity(absolute) instanceof WoodenPortalBlockEntity,
              "bottom middle holds the block entity");
        } else {
          helper.assertTrue(
              helper.getLevel().getBlockEntity(absolute) == null,
              "only bottom middle holds a block entity");
        }
      }
    }

    BlockPos blocked = new BlockPos(5, 2, 3);
    helper.setBlock(
        WoodenPortalBlock.cell(Direction.NORTH, blocked, PortalColumn.MIDDLE, 2), Blocks.STONE);
    ItemStack failed = place(helper, blocked, Direction.NORTH);
    helper.assertTrue(failed.getCount() == 1, "failed placement keeps the item");
    BlockPos middle =
        helper.absolutePos(
            WoodenPortalBlock.cell(Direction.NORTH, blocked, PortalColumn.MIDDLE, 0));
    helper.assertTrue(
        helper.getLevel().getBlockState(middle).isAir(), "blocked placement leaves no portal");
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void breakingAnyPartRemovesAllAndDropsExactlyOne(GameTestHelper helper) {
    floor(helper);
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        clearItems(helper);
        place(helper, A, Direction.NORTH);
        BlockPos part = helper.absolutePos(WoodenPortalBlock.cell(Direction.NORTH, A, column, row));
        helper.getLevel().destroyBlock(part, true);
        assertRemoved(helper, A, Direction.NORTH);
        helper.assertTrue(
            countPortalItems(helper) == 1,
            "breaking " + column + " row " + row + " drops one, found " + countPortalItems(helper));
        helper.assertFalse(
            PortalNetwork.get(helper.getLevel()).contains(triggerKey(helper, A, Direction.NORTH)),
            "network entry removed with the portal");
      }
    }
    clearItems(helper);
    helper.succeed();
  }

  @GameTest
  public void creativeBreakDropsNothing(GameTestHelper helper) {
    floor(helper);
    place(helper, A, Direction.NORTH);
    ServerLevel level = helper.getLevel();
    BlockPos part =
        helper.absolutePos(WoodenPortalBlock.cell(Direction.NORTH, A, PortalColumn.RIGHT, 1));
    BlockState state = level.getBlockState(part);
    Player creative = helper.makeMockPlayer(GameType.CREATIVE);
    creative.getAbilities().instabuild = true;
    creative.getAbilities().mayBuild = false;
    Block adjusted = state.getBlock();
    adjusted.playerWillDestroy(level, part, state, creative);
    level.removeBlock(part, false);
    assertRemoved(helper, A, Direction.NORTH);
    helper.assertTrue(countPortalItems(helper) == 0, "creative break drops none");
    helper.succeed();
  }

  @GameTest
  public void explosionDropsExactlyOne(GameTestHelper helper) {
    floor(helper);
    for (PortalColumn column : new PortalColumn[] {PortalColumn.MIDDLE, PortalColumn.LEFT}) {
      clearItems(helper);
      place(helper, A, Direction.NORTH);
      ServerLevel level = helper.getLevel();
      BlockPos part =
          helper.absolutePos(
              WoodenPortalBlock.cell(
                  Direction.NORTH, A, column, column == PortalColumn.MIDDLE ? 0 : 1));
      List<ItemStack> drops = new ArrayList<>();
      BlockState state = level.getBlockState(part);
      state.onExplosionHit(level, part, new Burst(level), (stack, pos) -> drops.add(stack));
      int dropped = countPortalItems(helper);
      for (ItemStack stack : drops) {
        if (stack.is(MineheimPortals.WOODEN_PORTAL_ITEM)) {
          dropped += stack.getCount();
        }
      }
      assertRemoved(helper, A, Direction.NORTH);
      helper.assertTrue(dropped == 1, "explosion drops one, found " + dropped);
    }
    clearItems(helper);
    helper.succeed();
  }

  @GameTest
  public void sameNamesLinkIgnoringCaseAndBothLightUp(GameTestHelper helper) {
    floor(helper);
    String link = unique(helper, "link");
    placeNamed(helper, A, Direction.NORTH, link);
    placeNamed(helper, B, Direction.NORTH, link.toUpperCase(Locale.ROOT));
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    PortalNetwork.Key a = key(helper, A, Direction.NORTH);
    PortalNetwork.Key b = key(helper, B, Direction.NORTH);
    helper.assertTrue(b.equals(network.partner(a)), "A links to B");
    helper.assertTrue(a.equals(network.partner(b)), "B links to A");
    assertLinked(helper, A, Direction.NORTH, true);
    assertLinked(helper, B, Direction.NORTH, true);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void differentNamesDoNotLink(GameTestHelper helper) {
    floor(helper);
    String first = unique(helper, "diffa");
    String second = unique(helper, "diffb");
    placeNamed(helper, A, Direction.NORTH, first);
    placeNamed(helper, B, Direction.NORTH, second);
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    helper.assertTrue(network.partner(key(helper, A, Direction.NORTH)) == null, "A unlinked");
    helper.assertTrue(network.partner(key(helper, B, Direction.NORTH)) == null, "B unlinked");
    assertLinked(helper, A, Direction.NORTH, false);
    assertLinked(helper, B, Direction.NORTH, false);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void thirdPortalWaitsAndTakesOverWhenOneIsBroken(GameTestHelper helper) {
    floor(helper);
    BlockPos c = new BlockPos(2, 2, 6);
    String waiting = unique(helper, "wait");
    placeNamed(helper, A, Direction.NORTH, waiting);
    placeNamed(helper, B, Direction.NORTH, waiting.toUpperCase(Locale.ROOT));
    placeNamed(helper, c, Direction.NORTH, waiting);
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    PortalNetwork.Key a = key(helper, A, Direction.NORTH);
    PortalNetwork.Key b = key(helper, B, Direction.NORTH);
    PortalNetwork.Key cKey = key(helper, c, Direction.NORTH);
    helper.assertTrue(b.equals(network.partner(a)), "first two linked");
    helper.assertTrue(network.partner(cKey) == null, "third waits");
    assertLinked(helper, c, Direction.NORTH, false);

    removePortal(helper, A, Direction.NORTH);
    helper.assertTrue(b.equals(network.partner(cKey)), "third takes over");
    helper.assertTrue(cKey.equals(network.partner(b)), "partner links back");
    assertLinked(helper, B, Direction.NORTH, true);
    assertLinked(helper, c, Direction.NORTH, true);
    removePortal(helper, B, Direction.NORTH);
    removePortal(helper, c, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void renamingRelinksAndCaseOnlyRenamingKeepsTheLink(GameTestHelper helper) {
    floor(helper);
    BlockPos c = new BlockPos(2, 2, 6);
    String link = unique(helper, "ren");
    String other = unique(helper, "oth");
    placeNamed(helper, A, Direction.NORTH, link);
    placeNamed(helper, B, Direction.NORTH, link);
    placeNamed(helper, c, Direction.NORTH, other);
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    PortalNetwork.Key a = key(helper, A, Direction.NORTH);
    PortalNetwork.Key b = key(helper, B, Direction.NORTH);
    PortalNetwork.Key cKey = key(helper, c, Direction.NORTH);
    helper.assertTrue(b.equals(network.partner(a)), "A and B linked");

    String upper = link.toUpperCase(Locale.ROOT);
    name(helper, A, Direction.NORTH, upper);
    helper.assertTrue(b.equals(network.partner(a)), "case-only rename keeps the link");
    helper.assertTrue(a.equals(network.partner(b)), "partner still linked");
    helper.assertTrue(upper.equals(network.name(a)), "name case updated");

    name(helper, A, Direction.NORTH, other);
    helper.assertTrue(cKey.equals(network.partner(a)), "renaming links A with C");
    helper.assertTrue(a.equals(network.partner(cKey)), "C links with A");
    helper.assertTrue(network.partner(b) == null, "B is left unlinked");
    assertLinked(helper, B, Direction.NORTH, false);
    assertLinked(helper, A, Direction.NORTH, true);
    assertLinked(helper, c, Direction.NORTH, true);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    removePortal(helper, c, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void survivalPlayerComesOutInFrontFacingAwayAndDoesNotBounceBack(GameTestHelper helper) {
    floor(helper);
    String travel = unique(helper, "trav");
    placeNamed(helper, A, Direction.NORTH, travel);
    placeNamed(helper, B, Direction.NORTH, travel);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    player.setNoGravity(true);
    enter(helper, player, A);
    BlockPos absB = helper.absolutePos(B);
    Vec3 expected = new Vec3(absB.getX() + 0.5, absB.getY(), absB.getZ() + 0.5 - 1.2);
    helper.assertTrue(
        near(player.position(), expected),
        "arrived in front of B at " + player.position() + ", expected " + expected);
    helper.assertTrue(
        Math.abs(Mth.wrapDegrees(player.getYRot() - Direction.NORTH.toYRot())) < 0.01F,
        "looking away from the portal, yaw " + player.getYRot());
    helper.assertTrue(player.getDeltaMovement().lengthSqr() < 1.0E-6, "arrived with zero speed");

    for (int i = 0; i < 5; i++) {
      player.applyEffectsFromBlocks(player.position(), player.position());
      player.tick();
    }
    helper.assertTrue(
        near(player.position(), expected), "did not bounce back, now " + player.position());
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void blockedFrontArrivesAtTheBack(GameTestHelper helper) {
    floor(helper);
    String blocked = unique(helper, "blk");
    placeNamed(helper, A, Direction.NORTH, blocked);
    placeNamed(helper, B, Direction.NORTH, blocked);
    helper.setBlock(new BlockPos(2, 2, 3), Blocks.STONE);
    helper.setBlock(new BlockPos(2, 3, 3), Blocks.STONE);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    player.setNoGravity(true);
    enter(helper, player, A);
    BlockPos absB = helper.absolutePos(B);
    Vec3 expected = new Vec3(absB.getX() + 0.5, absB.getY(), absB.getZ() + 0.5 + 1.2);
    helper.assertTrue(
        near(player.position(), expected),
        "arrived at the back of B at " + player.position() + ", expected " + expected);
    helper.assertTrue(
        Math.abs(Mth.wrapDegrees(player.getYRot() - Direction.SOUTH.toYRot())) < 0.01F,
        "looking away from the back, yaw " + player.getYRot());
    helper.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
    helper.setBlock(new BlockPos(2, 3, 3), Blocks.AIR);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void unlinkedPortalDoesNothing(GameTestHelper helper) {
    floor(helper);
    placeNamed(helper, A, Direction.NORTH, unique(helper, "solo"));
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    BlockPos absA = helper.absolutePos(A);
    Vec3 before = new Vec3(absA.getX() + 0.5, absA.getY(), absA.getZ() + 0.5);
    player.setPos(before);
    TeleportTransition destination =
        MineheimPortals.WOODEN_PORTAL.getPortalDestination(helper.getLevel(), player, absA);
    helper.assertTrue(destination == null, "an unlinked portal has no destination");
    player.applyEffectsFromBlocks(before, before);
    player.tick();
    helper.assertTrue(near(player.position(), before), "unlinked portal leaves the player");
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void travelSkipsAPartnerThatNoLongerStands(GameTestHelper helper) {
    floor(helper);
    String name = unique(helper, "gone");
    placeNamed(helper, A, Direction.NORTH, name);
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    PortalNetwork.Key gone = key(helper, new BlockPos(5, 2, 6), Direction.NORTH);
    network.add(gone, name);
    placeNamed(helper, B, Direction.NORTH, name);
    helper.assertTrue(
        gone.equals(network.partner(key(helper, A, Direction.NORTH))), "the gone portal is linked");

    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    TeleportTransition destination =
        MineheimPortals.WOODEN_PORTAL.getPortalDestination(
            helper.getLevel(), player, helper.absolutePos(A));
    helper.assertTrue(destination != null, "the first walk through already travels");
    helper.assertTrue(
        destination.position().distanceTo(Vec3.atBottomCenterOf(helper.absolutePos(B))) < 1.5,
        "it leads to the portal that stands");
    helper.assertTrue(!network.contains(gone), "the gone portal is forgotten");
    assertLinked(helper, B, Direction.NORTH, true);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void looseCowAndDroppedItemDoNotTravel(GameTestHelper helper) {
    floor(helper);
    String loose = unique(helper, "loose");
    placeNamed(helper, A, Direction.NORTH, loose);
    placeNamed(helper, B, Direction.NORTH, loose);
    BlockPos absB = helper.absolutePos(B);
    Cow cow = helper.spawn(EntityType.COW, new Vec3(2.5, 2.0, 1.5));
    cow.setNoAi(true);
    ItemEntity item = helper.spawnItem(Items.COBBLESTONE, 2.5F, 2.2F, 1.5F);
    helper.runAfterDelay(
        10,
        () -> {
          helper.assertTrue(cow.isAlive(), "the cow is still there");
          helper.assertTrue(item.isAlive(), "the item is still there");
          helper.assertTrue(
              cow.getZ() < absB.getZ() - 0.5, "the cow stayed at the source, z " + cow.getZ());
          helper.assertTrue(
              item.getZ() < absB.getZ() - 0.5, "the item stayed at the source, z " + item.getZ());
          removePortal(helper, A, Direction.NORTH);
          removePortal(helper, B, Direction.NORTH);
          helper.succeed();
        });
  }

  @GameTest
  public void riddenHorseCarriesItsRiderThroughThePortal(GameTestHelper helper) {
    floor(helper);
    String mount = unique(helper, "mount");
    placeNamed(helper, A, Direction.NORTH, mount);
    placeNamed(helper, B, Direction.NORTH, mount);
    Horse horse = helper.spawn(EntityType.HORSE, new Vec3(2.5, 2.0, 1.5));
    horse.setNoAi(true);
    Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
    rider.startRiding(horse, true, false);
    rider.setPos(horse.position());
    helper.runAfterDelay(
        10,
        () -> {
          BlockPos absB = helper.absolutePos(B);
          double expectedX = absB.getX() + 0.5;
          double expectedZ = absB.getZ() + 0.5 - 1.2;
          helper.assertTrue(
              Math.abs(horse.getX() - expectedX) < 0.2 && Math.abs(horse.getZ() - expectedZ) < 0.2,
              "the horse arrived at the other side, at " + horse.position());
          helper.assertTrue(rider.getVehicle() == horse, "the rider is still on the horse");
          helper.assertTrue(rider.distanceTo(horse) < 1.0, "the rider travelled with the horse");
          rider.stopRiding();
          helper.discard(rider);
          helper.discard(horse);
          removePortal(helper, A, Direction.NORTH);
          removePortal(helper, B, Direction.NORTH);
          helper.succeed();
        });
  }

  @GameTest
  public void ironInInventoryIsRefusedByNoOreThroughPortals(GameTestHelper helper) {
    floor(helper);
    String metal = unique(helper, "metal");
    placeNamed(helper, A, Direction.NORTH, metal);
    placeNamed(helper, B, Direction.NORTH, metal);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    player.getInventory().setItem(4, new ItemStack(Items.IRON_INGOT));
    BlockPos absA = helper.absolutePos(A);
    Vec3 source = new Vec3(absA.getX() + 0.5, absA.getY(), absA.getZ() + 0.5);
    player.setPos(source);
    player.applyEffectsFromBlocks(source, source);
    player.tick();
    helper.assertTrue(near(player.position(), source), "iron is refused by the portal");

    player.getInventory().clearContent();
    player.applyEffectsFromBlocks(source, source);
    player.tick();
    BlockPos absB = helper.absolutePos(B);
    Vec3 expected = new Vec3(absB.getX() + 0.5, absB.getY(), absB.getZ() + 0.5 - 1.2);
    helper.assertTrue(
        near(player.position(), expected),
        "without metal the player passes, at " + player.position());
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void woodenPortalRecipeCrafts(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    List<ItemStack> items = new ArrayList<>();
    for (int i = 0; i < 9; i++) {
      items.add(ItemStack.EMPTY);
    }
    items.set(0, new ItemStack(Items.OAK_LOG));
    items.set(1, new ItemStack(Items.ENDER_PEARL));
    items.set(2, new ItemStack(Items.OAK_LOG));
    items.set(3, new ItemStack(Items.OAK_LOG));
    items.set(4, ItemStack.EMPTY);
    items.set(5, new ItemStack(Items.OAK_LOG));
    items.set(6, new ItemStack(Items.OAK_LOG));
    items.set(7, ItemStack.EMPTY);
    items.set(8, new ItemStack(Items.OAK_LOG));
    CraftingInput input = CraftingInput.of(3, 3, items);
    var recipe =
        level
            .getServer()
            .getRecipeManager()
            .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
    helper.assertTrue(recipe.isPresent(), "the recipe matches logs and an ender pearl");
    ItemStack result = recipe.get().value().assemble(input);
    helper.assertTrue(
        result.is(MineheimPortals.WOODEN_PORTAL_ITEM) && result.getCount() == 1,
        "crafting gives one wooden portal, found " + result);

    MinecraftServer server = level.getServer();
    Set<ResourceKey<Recipe<?>>> taught = new HashSet<>();
    server
        .getAdvancements()
        .getAllAdvancements()
        .forEach(advancement -> taught.addAll(advancement.value().rewards().recipes()));
    ResourceKey<Recipe<?>> portalRecipe =
        ResourceKey.create(
            net.minecraft.core.registries.Registries.RECIPE,
            net.minecraft.resources.Identifier.fromNamespaceAndPath(
                MineheimPortals.MOD_ID, "wooden_portal"));
    helper.assertTrue(taught.contains(portalRecipe), "an advancement teaches the recipe");
    helper.succeed();
  }

  @GameTest
  public void networkSurvivesCodecRoundTrip(GameTestHelper helper) {
    PortalNetwork network = new PortalNetwork();
    PortalNetwork.Key a =
        new PortalNetwork.Key(
            GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 0)), Direction.NORTH);
    PortalNetwork.Key b =
        new PortalNetwork.Key(
            GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 10)), Direction.NORTH);
    PortalNetwork.Key c =
        new PortalNetwork.Key(
            GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 20)), Direction.NORTH);
    network.rename(a, "Home");
    network.rename(b, "HOME");
    network.rename(c, "home");
    helper.assertTrue(b.equals(network.partner(a)), "pair before encode");
    helper.assertTrue(network.partner(c) == null, "third waits before encode");

    Tag tag = PortalNetwork.CODEC.encodeStart(NbtOps.INSTANCE, network).getOrThrow();
    PortalNetwork decoded = PortalNetwork.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    helper.assertTrue(b.equals(decoded.partner(a)), "pair survives the round trip");
    helper.assertTrue(a.equals(decoded.partner(b)), "partner survives the round trip");
    helper.assertTrue(decoded.partner(c) == null, "waiting survives the round trip");
    helper.assertTrue("Home".equals(decoded.name(a)), "name survives the round trip");
    decoded.remove(b);
    helper.assertTrue(c.equals(decoded.partner(a)), "insertion order survives the round trip");
    helper.succeed();
  }

  @GameTest
  @SuppressWarnings("removal")
  public void serverRejectsRenameFromOutOfReach(GameTestHelper helper) {
    floor(helper);
    String start = unique(helper, "start");
    placeNamed(helper, A, Direction.NORTH, start);
    WoodenPortalBlockEntity entity = helper.getBlockEntity(A, WoodenPortalBlockEntity.class);
    ServerPlayer player = helper.makeMockServerPlayerInLevel();
    BlockPos absA = helper.absolutePos(A);
    player.setPos(absA.getX() + 30.0, absA.getY(), absA.getZ() + 30.0);
    WoodenPortalBlock.handleSetName(player, absA, "Far");
    helper.assertTrue(start.equals(entity.getName()), "out of reach rename is ignored");
    PortalNetwork network = PortalNetwork.get(helper.getLevel());
    helper.assertTrue(
        start.equals(network.name(key(helper, A, Direction.NORTH))),
        "out of reach rename does not reach the network");
    helper.discard(player);
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void placingOverSnowOrATallPlantKeepsThePortal(GameTestHelper helper) {
    floor(helper);
    ServerLevel level = helper.getLevel();
    BlockPos foot = helper.absolutePos(A);
    clearItems(helper);
    for (Block cover : new Block[] {Blocks.SNOW, Blocks.TALL_GRASS}) {
      for (int x = 1; x <= 3; x++) {
        helper.setBlock(new BlockPos(x, 1, 1), Blocks.GRASS_BLOCK);
      }
      if (cover == Blocks.TALL_GRASS) {
        DoublePlantBlock.placeAt(level, cover.defaultBlockState(), foot, Block.UPDATE_ALL);
      } else {
        level.setBlock(foot, cover.defaultBlockState(), Block.UPDATE_ALL);
      }
      ItemStack placed = place(helper, A, Direction.NORTH);
      helper.assertTrue(placed.isEmpty(), "placing over " + cover + " uses the item");
      assertLinked(helper, A, Direction.NORTH, false);
      helper.assertTrue(countPortalItems(helper) == 0, "nothing drops over " + cover);
      removePortal(helper, A, Direction.NORTH);
      clearItems(helper);
    }
    helper.succeed();
  }

  @GameTest
  public void lavaInFrontArrivesAtTheBack(GameTestHelper helper) {
    floor(helper);
    String name = unique(helper, "lava");
    placeNamed(helper, A, Direction.NORTH, name);
    placeNamed(helper, B, Direction.NORTH, name);
    helper.setBlock(new BlockPos(2, 2, 3), Blocks.LAVA);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    TeleportTransition arrival =
        MineheimPortals.WOODEN_PORTAL.getPortalDestination(
            helper.getLevel(), player, helper.absolutePos(A));
    double back = helper.absolutePos(B).getZ() + 0.5 + 1.2;
    helper.assertTrue(
        arrival != null && Math.abs(arrival.position().z - back) < 0.01,
        "arrives away from the lava, at " + (arrival == null ? null : arrival.position()));
    helper.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void lowCeilingForTheRiderArrivesAtTheBack(GameTestHelper helper) {
    floor(helper);
    String name = unique(helper, "low");
    placeNamed(helper, A, Direction.NORTH, name);
    placeNamed(helper, B, Direction.NORTH, name);
    helper.setBlock(new BlockPos(2, 4, 3), Blocks.STONE);
    Horse horse = helper.spawn(EntityType.HORSE, new Vec3(2.5, 2.0, 6.5));
    horse.setNoAi(true);
    Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
    rider.startRiding(horse, true, false);
    horse.positionRider(rider);
    TeleportTransition arrival =
        MineheimPortals.WOODEN_PORTAL.getPortalDestination(
            helper.getLevel(), horse, helper.absolutePos(A));
    double back = helper.absolutePos(B).getZ() + 0.5 + 1.2;
    helper.assertTrue(
        arrival != null && Math.abs(arrival.position().z - back) < 0.01,
        "arrives clear of the ceiling, at " + (arrival == null ? null : arrival.position()));
    rider.stopRiding();
    helper.discard(rider);
    helper.discard(horse);
    helper.setBlock(new BlockPos(2, 4, 3), Blocks.AIR);
    removePortal(helper, A, Direction.NORTH);
    removePortal(helper, B, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  @SuppressWarnings("removal")
  public void joiningInsideAPortalDoesNotTravel(GameTestHelper helper) {
    floor(helper);
    placeNamed(helper, A, Direction.NORTH, unique(helper, "join"));
    BlockPos foot = helper.absolutePos(A);
    Vec3 inside = new Vec3(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5);
    ServerPlayer joined = helper.makeMockServerPlayerInLevel();
    joined.setPos(inside);
    joined.portalProcess = null;
    joined.tickCount = 1;
    joined.applyEffectsFromBlocks(inside, inside);
    helper.assertTrue(joined.portalProcess == null, "a player who joins inside stays");
    helper.discard(joined);
    ServerPlayer walked = helper.makeMockServerPlayerInLevel();
    walked.setPos(inside);
    walked.portalProcess = null;
    walked.tickCount = 200;
    walked.applyEffectsFromBlocks(inside, inside);
    helper.assertTrue(walked.portalProcess != null, "a player who walks in travels");
    helper.discard(walked);
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  @SuppressWarnings("removal")
  public void renamingFromAReachableTopPartWorks(GameTestHelper helper) {
    floor(helper);
    placeNamed(helper, A, Direction.NORTH, unique(helper, "low"));
    BlockPos foot = helper.absolutePos(A);
    ServerPlayer player = helper.makeMockServerPlayerInLevel();
    player.setPos(foot.getX() + 0.5, foot.getY() + 6.5, foot.getZ() + 0.5);
    String renamed = unique(helper, "top");
    WoodenPortalBlock.handleSetName(player, foot, renamed);
    helper.assertTrue(
        renamed.equals(helper.getBlockEntity(A, WoodenPortalBlockEntity.class).getName()),
        "a part in reach is enough to rename");
    helper.discard(player);
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  @GameTest
  public void aRealBlastDropsExactlyOne(GameTestHelper helper) {
    floor(helper);
    clearItems(helper);
    place(helper, A, Direction.NORTH);
    BlockPos foot = helper.absolutePos(A);
    helper
        .getLevel()
        .explode(
            null,
            foot.getX() + 0.5,
            foot.getY() + 1.5,
            foot.getZ() + 0.5,
            2.0F,
            Level.ExplosionInteraction.TNT);
    assertRemoved(helper, A, Direction.NORTH);
    helper.assertTrue(
        countPortalItems(helper) == 1, "a blast drops one, found " + countPortalItems(helper));
    clearItems(helper);
    helper.succeed();
  }

  @GameTest
  public void linksReachAnotherDimension(GameTestHelper helper) {
    floor(helper);
    String name = unique(helper, "nether");
    placeNamed(helper, A, Direction.NORTH, name);
    ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
    BlockPos far = new BlockPos(8, 200, 8);
    MineheimPortals.WOODEN_PORTAL.raise(nether, far, Direction.NORTH);
    PortalNetwork.Key there =
        new PortalNetwork.Key(GlobalPos.of(nether.dimension(), far), Direction.NORTH);
    PortalNetwork.get(nether).add(there, name);
    TeleportTransition arrival =
        MineheimPortals.WOODEN_PORTAL.getPortalDestination(
            helper.getLevel(), helper.makeMockPlayer(GameType.SURVIVAL), helper.absolutePos(A));
    helper.assertTrue(
        arrival != null && arrival.newLevel() == nether, "the nether partner is the destination");
    nether.setBlock(far, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    helper.assertFalse(PortalNetwork.get(nether).contains(there), "breaking it clears its link");
    removePortal(helper, A, Direction.NORTH);
    helper.succeed();
  }

  private static final class Burst implements Explosion {
    private final ServerLevel level;

    private Burst(ServerLevel level) {
      this.level = level;
    }

    @Override
    public ServerLevel level() {
      return level;
    }

    @Override
    public BlockInteraction getBlockInteraction() {
      return Explosion.BlockInteraction.DESTROY;
    }

    @Override
    public LivingEntity getIndirectSourceEntity() {
      return null;
    }

    @Override
    public Entity getDirectSourceEntity() {
      return null;
    }

    @Override
    public float radius() {
      return 1.0F;
    }

    @Override
    public Vec3 center() {
      return Vec3.ZERO;
    }

    @Override
    public boolean canTriggerBlocks() {
      return false;
    }

    @Override
    public boolean shouldAffectBlocklikeEntities() {
      return false;
    }
  }
}
