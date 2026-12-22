package dev.cjber.mineheimmead.gametest;

import dev.cjber.mineheimmead.FermenterBlock;
import dev.cjber.mineheimmead.Kind;
import dev.cjber.mineheimmead.MineheimMead;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Real blocks in a real test world: filling, the roof rule, the timer, the batch and the meads. */
public final class FermenterGameTest {
  private static final BlockPos SPOT = new BlockPos(1, 1, 1);

  private static BlockHitResult hit(GameTestHelper helper) {
    return new BlockHitResult(
        helper.absolutePos(SPOT).getCenter(), Direction.UP, helper.absolutePos(SPOT), false);
  }

  private static BlockState state(GameTestHelper helper) {
    return helper.getLevel().getBlockState(helper.absolutePos(SPOT));
  }

  /** The test box has a ceiling, so a fermenter placed in it counts as roofed. */
  private static void place(GameTestHelper helper) {
    helper.setBlock(SPOT, MineheimMead.fermenter);
  }

  private static Player fill(GameTestHelper helper, Kind kind) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    ItemStack base = new ItemStack(MineheimMead.base(kind), 2);
    player.setItemInHand(InteractionHand.MAIN_HAND, base);
    state(helper)
        .useItemOn(base, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper));
    return player;
  }

  private static void finish(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    state(helper).tick(level, helper.absolutePos(SPOT), level.getRandom());
  }

  @GameTest
  public void baseFillsTheFermenterAndStartsTheClock(GameTestHelper helper) {
    place(helper);
    Player player = fill(helper, Kind.HEALING);
    BlockState now = state(helper);
    helper.assertTrue(now.getValue(FermenterBlock.KIND) == Kind.HEALING, "kind is healing");
    helper.assertFalse(now.getValue(FermenterBlock.READY), "a new batch is not ready");
    helper.assertTrue(
        player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1, "one base is used");
    helper.assertTrue(
        helper
            .getLevel()
            .getBlockTicks()
            .hasScheduledTick(helper.absolutePos(SPOT), MineheimMead.fermenter),
        "the batch has a scheduled finish");
    helper.succeed();
  }

  @GameTest
  public void aFilledFermenterTakesNoSecondBase(GameTestHelper helper) {
    place(helper);
    Player player = fill(helper, Kind.HEALING);
    ItemStack second = new ItemStack(MineheimMead.base(Kind.WARDING));
    state(helper)
        .useItemOn(second, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper));
    helper.assertTrue(state(helper).getValue(FermenterBlock.KIND) == Kind.HEALING, "still healing");
    helper.assertTrue(second.getCount() == 1, "the second base is kept");
    helper.succeed();
  }

  @GameTest
  public void otherItemsAreNotAccepted(GameTestHelper helper) {
    place(helper);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    ItemStack honey = new ItemStack(net.minecraft.world.item.Items.HONEY_BOTTLE);
    state(helper)
        .useItemOn(honey, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper));
    helper.assertTrue(state(helper).getValue(FermenterBlock.KIND) == Kind.EMPTY, "still empty");
    helper.succeed();
  }

  /** Staged high above the test box, whose own ceiling would otherwise count as a roof. */
  @GameTest
  public void underOpenSkyTheBatchWaitsForARoof(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos at = helper.absolutePos(SPOT).atY(120);
    level.setBlock(at, MineheimMead.fermenter.defaultBlockState(), Block.UPDATE_ALL);
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    ItemStack base = new ItemStack(MineheimMead.base(Kind.SWIFTNESS));
    level
        .getBlockState(at)
        .useItemOn(
            base,
            level,
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(at.getCenter(), Direction.UP, at, false));
    level.getBlockState(at).tick(level, at, level.getRandom());
    helper.assertFalse(
        level.getBlockState(at).getValue(FermenterBlock.READY), "not ready under open sky");
    helper.assertTrue(
        level.getBlockTicks().hasScheduledTick(at, MineheimMead.fermenter),
        "the check is repeated");
    level.setBlock(at.above(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
    level.getBlockState(at).tick(level, at, level.getRandom());
    helper.assertTrue(level.getBlockState(at).getValue(FermenterBlock.READY), "ready once roofed");
    level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    level.setBlock(at.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    helper.succeed();
  }

  @GameTest
  public void aReadyBatchGivesSixMeadsAndEmptiesTheFermenter(GameTestHelper helper) {
    place(helper);
    Player player = fill(helper, Kind.WARDING);
    finish(helper);
    state(helper).useWithoutItem(helper.getLevel(), player, hit(helper));
    helper.assertTrue(state(helper).getValue(FermenterBlock.KIND) == Kind.EMPTY, "emptied");
    helper.assertFalse(state(helper).getValue(FermenterBlock.READY), "no longer ready");
    int meads = 0;
    for (ItemEntity entity :
        helper
            .getLevel()
            .getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(SPOT)).inflate(3))) {
      if (entity.getItem().is(MineheimMead.mead(Kind.WARDING))) {
        meads += entity.getItem().getCount();
      }
    }
    helper.assertTrue(meads == FermenterBlock.BATCH, "six meads dropped, found " + meads);
    helper.succeed();
  }

  @GameTest
  public void anUnfinishedBatchCannotBeTaken(GameTestHelper helper) {
    place(helper);
    Player player = fill(helper, Kind.HEALING);
    state(helper).useWithoutItem(helper.getLevel(), player, hit(helper));
    helper.assertTrue(state(helper).getValue(FermenterBlock.KIND) == Kind.HEALING, "kept");
    helper.assertFalse(state(helper).getValue(FermenterBlock.READY), "still fermenting");
    helper.succeed();
  }

  @GameTest
  public void breakingAFermentingBarrelReturnsTheBase(GameTestHelper helper) {
    place(helper);
    fill(helper, Kind.SWIFTNESS);
    helper.getLevel().destroyBlock(helper.absolutePos(SPOT), false);
    helper.assertItemEntityPresent(MineheimMead.base(Kind.SWIFTNESS), SPOT, 3);
    helper.succeed();
  }

  @GameTest
  public void replacementStartsItsOwnBatchTimer(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos at = helper.absolutePos(SPOT);
    BlockPos adjacent = at.east();
    place(helper);
    // Stand in for a batch with two ticks left, alongside an independent timer.
    level.scheduleTick(at, MineheimMead.fermenter, 2);
    fill(helper, Kind.HEALING);
    level.setBlock(adjacent, state(helper), Block.UPDATE_ALL);
    level.scheduleTick(adjacent, MineheimMead.fermenter, 2);
    level.destroyBlock(at, false);
    place(helper);
    fill(helper, Kind.WARDING);

    helper.runAfterDelay(
        4,
        () -> {
          helper.assertTrue(
              level.getBlockState(adjacent).getValue(FermenterBlock.READY), "neighbor finished");
          helper.assertFalse(
              state(helper).getValue(FermenterBlock.READY), "new batch still brewing");
          helper.assertTrue(
              level.getBlockTicks().hasScheduledTick(at, MineheimMead.fermenter),
              "replacement has its own timer");
          helper.succeed();
        });
  }

  @SafeVarargs
  private static void drink(GameTestHelper helper, Kind kind, Holder<MobEffect>... effects) {
    Player player = helper.makeMockPlayer(GameType.SURVIVAL);
    new ItemStack(MineheimMead.mead(kind)).finishUsingItem(helper.getLevel(), player);
    for (Holder<MobEffect> effect : effects) {
      helper.assertTrue(
          player.hasEffect(effect), kind + " mead gives " + effect.getRegisteredName());
      helper.assertTrue(
          player.getEffect(effect).getDuration() > 5000, "and it lasts about five minutes");
    }
    helper.succeed();
  }

  @GameTest
  public void healingMeadRegenerates(GameTestHelper helper) {
    drink(helper, Kind.HEALING, MobEffects.REGENERATION);
  }

  @GameTest
  public void swiftnessMeadQuickensAndLifts(GameTestHelper helper) {
    drink(helper, Kind.SWIFTNESS, MobEffects.SPEED, MobEffects.JUMP_BOOST);
  }

  @GameTest
  public void wardingMeadToughens(GameTestHelper helper) {
    drink(helper, Kind.WARDING, MobEffects.RESISTANCE);
  }

  @GameTest
  public void everyMeadRecipeCanBeUnlocked(GameTestHelper helper) {
    MinecraftServer server = helper.getLevel().getServer();
    Set<ResourceKey<Recipe<?>>> taught =
        server.getAdvancements().getAllAdvancements().stream()
            .flatMap(advancement -> advancement.value().rewards().recipes().stream())
            .collect(Collectors.toSet());
    for (var recipe : server.getRecipeManager().getRecipes()) {
      if (recipe.id().identifier().getNamespace().equals("mineheim_mead")) {
        helper.assertTrue(taught.contains(recipe.id()), "nothing teaches " + recipe.id());
      }
    }
    helper.succeed();
  }
}
