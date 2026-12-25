package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.boss.Bosses;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** What the offering stone takes and when it calls its boss. */
public final class OfferingGameTest {
  private static final String ALONE = "mineheim_wilds_test:offering";
  private static final BlockPos STONE = new BlockPos(3, 1, 3);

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
