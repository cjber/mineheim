package dev.cjber.mineheimfixes.gametest;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.jmb19905.niftycarts.NiftyCarts;
import net.jmb19905.niftycarts.entity.AbstractDrawnEntity;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** Useful Carts as the pack ships it: who pulls which cart, and what a cart may carry where. */
public final class CartGameTest {
  private static final Vec3 CART = new Vec3(1.5, 2, 4.5);
  private static final Vec3 PULLER = new Vec3(3.9, 2, 4.5);

  private static void floor(GameTestHelper helper) {
    for (int x = 0; x < 8; x++) {
      for (int z = 0; z < 8; z++) {
        helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
      }
    }
  }

  private static ServerPlayer player(GameTestHelper helper) {
    ServerPlayer player =
        FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "carter"));
    Vec3 pos = helper.absoluteVec(PULLER);
    player.setPos(pos.x, pos.y, pos.z);
    player.setOnGround(true);
    return player;
  }

  private static Entity horse(GameTestHelper helper) {
    return helper.spawnWithNoFreeWill(EntityType.HORSE, PULLER);
  }

  /** Walks the puller three blocks and expects the cart to come along, still hitched. */
  private static void assertFollows(
      GameTestHelper helper, AbstractDrawnEntity cart, Entity puller) {
    cart.setPulling(puller);
    // A hitched cart first draws up to its own length behind the puller.
    double[] start = new double[1];
    helper.runAfterDelay(10, () -> start[0] = cart.getX());
    for (int tick = 11; tick <= 40; tick++) {
      helper.runAfterDelay(
          tick, () -> puller.setPos(puller.getX() + 0.1, puller.getY(), puller.getZ()));
    }
    helper.runAfterDelay(
        45,
        () -> {
          helper.assertTrue(cart.getPulling() == puller, "the cart stays hitched");
          helper.assertTrue(cart.getX() - start[0] > 2, "the cart follows its puller");
          helper.succeed();
        });
  }

  /** Jumps the puller as a portal does, and expects the cart to stay where it was. */
  private static void assertLeftBehind(
      GameTestHelper helper, AbstractDrawnEntity cart, Entity puller) {
    ((Container) cart).setItem(0, new ItemStack(Items.IRON_INGOT));
    cart.setPulling(puller);
    double[] start = new double[1];
    helper.runAfterDelay(
        5,
        () -> {
          start[0] = cart.getX();
          helper.assertTrue(cart.getPulling() == puller, "the cart is hitched");
          puller.teleport(
              new TeleportTransition(
                  helper.getLevel(),
                  puller.position().add(3, 0, 0),
                  Vec3.ZERO,
                  puller.getYRot(),
                  puller.getXRot(),
                  TeleportTransition.DO_NOTHING));
        });
    helper.runAfterDelay(
        15,
        () -> {
          helper.assertTrue(cart.getPulling() == null, "the cart is unhitched");
          helper.assertTrue(Math.abs(cart.getX() - start[0]) < 0.5, "the cart does not follow");
          helper.succeed();
        });
  }

  @GameTest
  public void onlyTheHandCartIsPulledOnFoot(GameTestHelper helper) {
    floor(helper);
    ServerPlayer player = player(helper);
    for (EntityType<? extends AbstractDrawnEntity> type :
        List.of(
            NiftyCarts.SUPPLY_CART_ENTITY,
            NiftyCarts.ANIMAL_CART_ENTITY,
            NiftyCarts.PLOW_ENTITY,
            NiftyCarts.SEED_DRILL_ENTITY,
            NiftyCarts.REAPER_ENTITY,
            NiftyCarts.WAGON_ENTITY)) {
      AbstractDrawnEntity cart = helper.spawn(type, CART);
      cart.setPulling(player);
      helper.assertTrue(cart.getPulling() == null, type + " is not pulled on foot");
      cart.discard();
    }
    helper.succeed();
  }

  @GameTest
  public void cartStaysWhenItsHorseChangesDimension(GameTestHelper helper) {
    floor(helper);
    AbstractDrawnEntity cart = helper.spawn(NiftyCarts.SUPPLY_CART_ENTITY, CART);
    Entity horse = horse(helper);
    cart.setPulling(horse);
    helper.runAfterDelay(
        5,
        () -> {
          ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
          Entity arrived =
              horse.teleport(
                  new TeleportTransition(
                      nether, horse.position(), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
          helper.assertTrue(arrived.level() == nether, "the horse is in the nether");
          arrived.discard();
        });
    helper.runAfterDelay(
        15,
        () -> {
          helper.assertTrue(cart.isAlive() && cart.level() == helper.getLevel(), "the cart stays");
          helper.assertTrue(cart.getPulling() == null, "the cart is unhitched");
          helper.succeed();
        });
  }

  @GameTest
  public void cartDoesNotFollowAHorseThroughAPortal(GameTestHelper helper) {
    floor(helper);
    assertLeftBehind(helper, helper.spawn(NiftyCarts.SUPPLY_CART_ENTITY, CART), horse(helper));
  }

  @GameTest
  public void cartDoesNotFollowAPlayerThroughAPortal(GameTestHelper helper) {
    floor(helper);
    assertLeftBehind(helper, helper.spawn(NiftyCarts.HAND_CART_ENTITY, CART), player(helper));
  }

  @GameTest(maxTicks = 60)
  public void playerPullsTheHandCart(GameTestHelper helper) {
    floor(helper);
    AbstractDrawnEntity cart = helper.spawn(NiftyCarts.HAND_CART_ENTITY, CART);
    cart.setPulling(horse(helper));
    helper.assertTrue(cart.getPulling() == null, "a horse does not pull a hand cart");
    assertFollows(helper, cart, player(helper));
  }

  @GameTest(maxTicks = 60)
  public void horsePullsTheSupplyCart(GameTestHelper helper) {
    floor(helper);
    assertFollows(helper, helper.spawn(NiftyCarts.SUPPLY_CART_ENTITY, CART), horse(helper));
  }

  @GameTest(maxTicks = 60)
  public void horsePullsTheWagon(GameTestHelper helper) {
    floor(helper);
    assertFollows(helper, helper.spawn(NiftyCarts.WAGON_ENTITY, CART), horse(helper));
  }

  /** Useful Carts alone only shows the wagon to a player who happens to carry wool. */
  // Fake players never earn advancements, and the game has no other mock that does.
  @SuppressWarnings("removal")
  @GameTest
  public void aWheelPutsTheWagonInTheRecipeBook(GameTestHelper helper) {
    ServerPlayer player = helper.makeMockServerPlayerInLevel();
    ItemStack wheel = new ItemStack(NiftyCarts.WHEEL);
    player.getInventory().setItem(0, wheel);
    CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), wheel);
    helper.assertTrue(
        player
            .getRecipeBook()
            .contains(
                ResourceKey.create(
                    Registries.RECIPE,
                    Identifier.fromNamespaceAndPath("usefulcarts", "oak_wagon"))),
        "the oak wagon is unlocked");
    helper.succeed();
  }
}
