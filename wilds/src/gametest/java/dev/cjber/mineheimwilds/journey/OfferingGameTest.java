package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.boss.BossMob;
import dev.cjber.mineheimwilds.boss.Bosses;
import dev.cjber.mineheimwilds.boss.Ground;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What the offering stone takes and when it calls its boss. */
public final class OfferingGameTest {
  private static final String ALONE = "mineheim_wilds_test:offering";
  private static final String CALLING = "mineheim_wilds_test:calling";
  private static final BlockPos STONE = new BlockPos(3, 1, 3);

  @GameTest(environment = CALLING, maxTicks = 400)
  public void theBossRisesAcrossTheStoneOnTheRingFloor(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    for (Tier tier : Tier.values()) {
      AltarSite.Site site =
          AltarSite.place(helper, tier, new ChunkPos(500 + 20 * tier.ordinal(), 500));
      BlockPos stone = site.stone();
      Boss kind = OfferingStone.boss(level.getBlockState(stone));
      double centreX = stone.getX() + 0.5;
      double centreZ = stone.getZ() + 0.5;
      for (Direction side : Direction.Plane.HORIZONTAL) {
        BlockPos stand = stone.offset(side.getStepX() * 2, -1, side.getStepZ() * 2);
        TestPlayer player = TestPlayer.join(helper, AltarSite.relative(helper, stand));
        BlockPos relStone = AltarSite.relative(helper, stone);
        player.setItemInHand(InteractionHand.MAIN_HAND, Offering.of(kind).stack());
        helper.useBlock(relStone, player);
        String where = tier + " with the player to the " + side;
        List<BossMob> called =
            level.getEntitiesOfClass(
                BossMob.class,
                new AABB(stone).inflate(8),
                mob -> mob.boss() == kind && mob.isAlive());
        helper.assertValueEqual(called.size(), 1, "bosses called " + where);
        BossMob boss = called.getFirst();
        double ground = Ground.below(level, boss.getX(), stone.getY() + 1, boss.getZ());
        helper.assertTrue(
            Math.abs(boss.getY() - ground) < 0.001 && boss.getY() <= stone.getY() - 1 + 0.001,
            where + ": feet at " + boss.getY() + " instead of the ring floor");
        helper.assertTrue(level.noCollision(boss), where + ": the boss overlaps a block");
        double across =
            (boss.getX() - centreX) * (player.getX() - centreX)
                + (boss.getZ() - centreZ) * (player.getZ() - centreZ);
        helper.assertTrue(across <= 1e-6, where + ": the boss is not across the stone");
        Vec3 to = player.position().subtract(boss.position());
        helper.assertTrue(
            boss.getLookAngle().x * to.x + boss.getLookAngle().z * to.z > 0,
            where + ": the boss does not face the player");
        boss.discard();
        player.leave();
      }
    }
    helper.succeed();
  }

  @GameTest(environment = ALONE)
  public void theOfferingCallsTheBossOnceAndNotAgainWhileItIsAwake(GameTestHelper helper) {
    TestPlayer player = beside(helper, Boss.ROTVID);
    ItemStack copper = new ItemStack(Items.COPPER_INGOT, 20);
    player.setItemInHand(InteractionHand.MAIN_HAND, copper);

    helper.useBlock(STONE, player);
    helper.assertValueEqual(copper.getCount(), 12, "ingots left after the offering");
    helper.assertValueEqual(called(helper, Boss.ROTVID).size(), 1, "bosses at the altar");

    helper.useBlock(STONE, player);
    helper.assertValueEqual(copper.getCount(), 12, "ingots left while the boss is awake");
    helper.assertValueEqual(called(helper, Boss.ROTVID).size(), 1, "bosses at the altar still");
    helper.assertValueEqual(player.told(), "altar.mineheim_wilds.awake", "the action bar");

    called(helper, Boss.ROTVID).forEach(Entity::discard);
    helper.useBlock(STONE, player);
    helper.assertValueEqual(copper.getCount(), 4, "ingots left after fighting it again");
    called(helper, Boss.ROTVID).forEach(Entity::discard);
    player.leave();
    helper.succeed();
  }

  @GameTest(environment = ALONE)
  public void aShieldGoesUpInFrontOfTheStoneWhileTheBossIsAwake(GameTestHelper helper) {
    TestPlayer player = beside(helper, Boss.ROTVID);
    ServerLevel level = helper.getLevel();
    BlockPos stone = helper.absolutePos(STONE);
    BlockHitResult hit = new BlockHitResult(stone.getCenter(), Direction.WEST, stone, false);
    Bosses.summon(level, stone, Boss.ROTVID, player.position());
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_SWORD));
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
    for (InteractionHand hand : InteractionHand.values()) {
      helper.assertValueEqual(
          player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand, hit),
          InteractionResult.PASS,
          "what the stone does with the " + hand);
    }
    called(helper, Boss.ROTVID).forEach(Entity::discard);
    player.leave();
    helper.succeed();
  }

  @GameTest(environment = ALONE)
  public void eachStoneNamesItsOfferingAndTakesNothingElse(GameTestHelper helper) {
    for (Boss boss : Boss.values()) {
      TestPlayer player = beside(helper, boss);
      ItemStack tooFew = Offering.of(boss).stack();
      tooFew.shrink(1);
      for (ItemStack held :
          List.of(ItemStack.EMPTY, new ItemStack(Items.ROTTEN_FLESH, 64), tooFew)) {
        int count = held.getCount();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        helper.useBlock(STONE, player);
        helper.assertValueEqual(
            player.told(), "altar.mineheim_wilds.wants", boss.id() + " with " + held);
        helper.assertValueEqual(held.getCount(), count, "what is left of " + held);
      }
      helper.assertTrue(called(helper, boss).isEmpty(), boss.id() + " stays away");
      player.leave();
    }
    helper.succeed();
  }

  @GameTest(environment = ALONE)
  public void aPeacefulWorldKeepsTheOffering(GameTestHelper helper) {
    MinecraftServer server = helper.getLevel().getServer();
    Difficulty before = helper.getLevel().getDifficulty();
    TestPlayer player = beside(helper, Boss.ISGRIM);
    ItemStack gold = new ItemStack(Items.GOLD_INGOT, 8);
    player.setItemInHand(InteractionHand.MAIN_HAND, gold);
    server.setDifficulty(Difficulty.PEACEFUL, true);
    try {
      helper.useBlock(STONE, player);
    } finally {
      server.setDifficulty(before, true);
    }
    helper.assertValueEqual(gold.getCount(), 8, "ingots left");
    helper.assertValueEqual(player.told(), "altar.mineheim_wilds.peaceful", "the action bar");
    player.leave();
    helper.succeed();
  }

  @GameTest
  public void theWitherAndTheDragonLeaveTheStoneStanding(GameTestHelper helper) {
    BlockState stone = Journey.OFFERING_STONE.defaultBlockState();
    helper.assertFalse(WitherBoss.canDestroy(stone), "the wither breaks it");
    helper.assertTrue(stone.is(BlockTags.DRAGON_IMMUNE), "the dragon leaves it");
    helper.succeed();
  }

  private static TestPlayer beside(GameTestHelper helper, Boss boss) {
    helper.setBlock(
        STONE,
        Journey.OFFERING_STONE.defaultBlockState().setValue(OfferingStone.TIER, boss.tier()));
    return TestPlayer.join(helper, STONE.west());
  }

  private static List<? extends Entity> called(GameTestHelper helper, Boss boss) {
    return helper.getEntities(Bosses.type(boss), STONE, 5);
  }
}
