package dev.cjber.mineheimwilds.gametest;

import dev.cjber.mineheimwilds.Danger;
import dev.cjber.mineheimwilds.sea.SeaItems;
import dev.cjber.mineheimwilds.sea.Serpent;
import dev.cjber.mineheimwilds.sea.Serpent.State;
import dev.cjber.mineheimwilds.sea.SerpentPart;
import dev.cjber.mineheimwilds.sea.SerpentSpawner;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The sea serpent hunts crews in deep water, can be fought from the deck, and gives up. */
public final class SerpentGameTest {
  private static final String NIGHT = "mineheim-wilds-gametest:night";
  private static final String DAY = "mineheim-wilds-gametest:day";

  private static Serpent serpent(Basin sea, double x, double z) {
    Serpent serpent = SeaItems.SERPENT.create(sea.level, EntitySpawnReason.COMMAND);
    Vec3 at = sea.surface().add(x, -6, z);
    serpent.snapTo(at.x, at.y, at.z);
    sea.level.addFreshEntity(serpent);
    return serpent;
  }

  /** A serpent that stays where it is put, with its head this high and its body to the north. */
  private static Serpent still(Basin sea, double up) {
    Serpent serpent = SeaItems.SERPENT.create(sea.level, EntitySpawnReason.COMMAND);
    Vec3 at = sea.surface().add(0, up, 3);
    serpent.snapTo(at.x, at.y, at.z);
    serpent.setNoAi(true);
    sea.level.addFreshEntity(serpent);
    return serpent;
  }

  @GameTest(environment = NIGHT)
  public void comesOnlyForACrewInDeepWater(GameTestHelper helper) {
    Basin sea = new Basin(helper, 0, 46);
    ServerPlayer player = sea.player();
    AbstractBoat boat = sea.boat();
    helper.assertTrue(SerpentSpawner.quarry(player) != null, "a swimmer at their boat is crew");
    player.startRiding(boat, true, false);
    helper.assertTrue(SerpentSpawner.quarry(player) == boat, "it comes for the boat");

    player.setGameMode(GameType.CREATIVE);
    helper.assertTrue(SerpentSpawner.quarry(player) == null, "not for a creative player");
    player.setGameMode(GameType.SURVIVAL);
    sea.fillBiome(Biomes.OCEAN, -96, 96);
    helper.assertTrue(SerpentSpawner.quarry(player) == null, "not in the shallower ocean");
    sea.fillBiome(Biomes.DEEP_OCEAN, -96, 96);
    sea.level.setBlockAndUpdate(sea.middle.offset(12, -5, 0), Blocks.STONE.defaultBlockState());
    helper.assertTrue(SerpentSpawner.quarry(player) == null, "not where a reef lies near");
    sea.level.setBlockAndUpdate(sea.middle.offset(12, -5, 0), Blocks.WATER.defaultBlockState());

    Serpent serpent = SerpentSpawner.spawn(sea.level, boat);
    helper.assertTrue(serpent != null, "it comes");
    double distance = serpent.position().subtract(boat.position()).horizontalDistance();
    helper.assertTrue(distance > 28, "it starts well away, not " + distance);
    helper.assertTrue(serpent.getY() < sea.surface().y - 6, "it starts out of sight");
    helper.assertTrue(SerpentSpawner.quarry(player) == null, "the crew then gets a long rest");
    serpent.discard();
    sea.leave(player);
    boat.discard();
    helper.succeed();
  }

  @GameTest(environment = NIGHT, maxTicks = 1500)
  public void warnsThenStrikesWithoutHarmToTheBoat(GameTestHelper helper) {
    Basin sea = new Basin(helper, 1, 30);
    ServerPlayer player = sea.player();
    AbstractBoat boat = sea.boat();
    player.startRiding(boat, true, false);
    Serpent serpent = serpent(sea, 18, 0);
    List<Vec3> path = new ArrayList<>();
    int[] warned = {0};
    double[] highest = {-99};
    helper.onEachTick(() -> {
      if (serpent.isRemoved()) {
        return;
      }
      player.doTick();
      State state = serpent.state();
      warned[0] = state == State.REAR ? warned[0] + 1 : state == State.STRIKE ? warned[0] : 0;
      if (state == State.STRIKE) {
        helper.assertTrue(
            warned[0] >= Serpent.REAR_TICKS, "it warned for only " + warned[0] + " ticks");
      }
      Vec3 head = serpent.getBoundingBox().getCenter();
      path.add(head);
      highest[0] = Math.max(highest[0], head.y - sea.surface().y);
      if (state == State.CIRCLE && path.size() > 100) {
        for (SerpentPart part : serpent.parts()) {
          Vec3 middle = part.getBoundingBox().getCenter();
          double off = path.stream().mapToDouble(middle::distanceTo).min().orElseThrow();
          helper.assertTrue(off < 1.2, "the body left the path of the head by " + off);
        }
      }
      if (player.getHealth() < player.getMaxHealth()) {
        helper.assertTrue(state == State.REEL || state == State.STRIKE, "hurt in " + state);
        helper.assertTrue(highest[0] > 4, "it stood only " + highest[0] + " above the water");
        helper.assertTrue(boat.isAlive() && boat.getDamage() == 0, "the boat is unharmed");
        helper.assertTrue(player.getVehicle() == boat, "the player keeps their seat");
        sea.leave(player);
        boat.discard();
        serpent.discard();
        helper.succeed();
      }
    });
  }

  @GameTest(environment = NIGHT, maxTicks = 1500)
  public void movingAfterItAimsDodgesTheStrike(GameTestHelper helper) {
    Basin sea = new Basin(helper, 2, 30);
    ServerPlayer player = sea.castaway();
    Serpent serpent = serpent(sea, 18, 0);
    int[] rearing = {0};
    helper.onEachTick(() -> {
      if (serpent.isRemoved()) {
        return;
      }
      player.doTick();
      State state = serpent.state();
      rearing[0] = state == State.REAR ? rearing[0] + 1 : rearing[0];
      if (rearing[0] >= 22) {
        // Four blocks in the last eight ticks is a walk along the deck.
        Vec3 across =
            new Vec3(0, 1, 0).cross(serpent.position().subtract(player.position())).normalize();
        if (rearing[0]++ < 32) {
          player.setPos(player.position().add(across.scale(0.4)));
        }
      }
      if (state == State.REEL) {
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the strike missed");
        sea.leave(player);
        serpent.discard();
        helper.succeed();
      }
    });
  }

  @GameTest(environment = NIGHT, maxTicks = 1500)
  public void theScaleShieldTurnsTheStrike(GameTestHelper helper) {
    Basin sea = new Basin(helper, 3, 30);
    turnsOneStrike(helper, sea, sea.castaway());
  }

  /** Blocking Overhaul replaces the call that tells an attacker its blow was blocked. */
  @GameTest(environment = NIGHT, maxTicks = 1500)
  public void theShieldTurnsTheStrikeWhenAnotherModHandlesTheBlock(GameTestHelper helper) {
    Basin sea = new Basin(helper, 12, 30);
    ServerPlayer player =
        sea.castaway((server, level, profile, settings) ->
            new ServerPlayer(server, level, profile, settings) {
              @Override
              protected void blockUsingItem(ServerLevel level, LivingEntity attacker) {}
            });
    turnsOneStrike(helper, sea, player);
  }

  private static void turnsOneStrike(GameTestHelper helper, Basin sea, ServerPlayer player) {
    ItemStack shield = new ItemStack(SeaItems.SCALE_SHIELD);
    player.setItemInHand(InteractionHand.OFF_HAND, shield);
    Serpent serpent = serpent(sea, 18, 0);
    int[] reeling = {0};
    int[] worn = {0};
    int[] blows = {0};
    helper.onEachTick(() -> {
      if (serpent.isRemoved()) {
        return;
      }
      player.doTick();
      player.lookAt(EntityAnchorArgument.Anchor.EYES, serpent.getBoundingBox().getCenter());
      if (!player.isUsingItem()) {
        player.startUsingItem(InteractionHand.OFF_HAND);
      }
      if (shield.getDamageValue() > worn[0]) {
        worn[0] = shield.getDamageValue();
        blows[0]++;
      }
      if (serpent.state() == State.REEL) {
        reeling[0]++;
      } else if (reeling[0] > 0) {
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "the shield held");
        helper.assertTrue(blows[0] == 1, "one strike is one blow, not " + blows[0]);
        helper.assertTrue(reeling[0] > 25, "the head hangs in reach, not " + reeling[0] + " ticks");
        sea.leave(player);
        serpent.discard();
        helper.succeed();
      }
    });
  }

  @GameTest(environment = NIGHT, maxTicks = 100)
  @SuppressWarnings("deprecation") // The server looks an attacked part up this way.
  public void everyPartOfTheBodyCanBeHit(GameTestHelper helper) {
    Basin sea = new Basin(helper, 4, 30);
    ServerPlayer player = sea.player();
    Serpent serpent = still(sea, 0);
    helper
        .startSequence()
        .thenIdle(3)
        .thenExecute(() -> {
          helper.assertTrue(serpent.is(Danger.BOSSES), "it is a boss");
          helper.assertTrue(serpent.getMaxHealth() == 150, "so its health is not scaled");
          AbstractBoat boat = sea.boat();
          for (SerpentPart part : serpent.parts()) {
            helper.assertTrue(
                sea.level.getEntityOrPart(part.getId()) == part, "a client can name the part");
            helper.assertTrue(
                sea.level
                    .getEntities(player, part.getBoundingBox(), EntitySelector.CAN_BE_PICKED)
                    .contains(part),
                "the crosshair finds the part");
            helper.assertTrue(
                sea.level.getEntities(boat, part.getBoundingBox(), entity -> true).stream()
                    .noneMatch(hit -> hit instanceof SerpentPart || hit instanceof Serpent),
                "a hull does not");
            float before = serpent.getHealth();
            serpent.invulnerableTime = 0;
            player.attack(part);
            helper.assertTrue(serpent.getHealth() < before, "a blow to the part hurts it");
          }
          boat.discard();
          float left = serpent.getHealth();
          var bolt = EntityType.LIGHTNING_BOLT.create(sea.level, EntitySpawnReason.COMMAND);
          for (SerpentPart part : serpent.parts()) {
            serpent.invulnerableTime = 0;
            part.thunderHit(sea.level, bolt);
          }
          helper.assertTrue(serpent.getHealth() == left, "lightning does not hurt it");
          serpent.setHealth(serpent.getMaxHealth());
          serpent.invulnerableTime = 0;
          Vec3 tail = serpent.parts()[14].getBoundingBox().getCenter();
          Arrow arrow =
              new Arrow(
                  sea.level,
                  tail.x + 3,
                  tail.y,
                  tail.z,
                  new ItemStack(Items.ARROW),
                  new ItemStack(Items.BOW));
          arrow.setOwner(player);
          arrow.shoot(-1, 0.02, 0, 2, 0);
          sea.level.addFreshEntity(arrow);
        })
        .thenWaitUntil(() ->
            helper.assertTrue(
                serpent.getHealth() < serpent.getMaxHealth(), "an arrow hurts the tail"))
        .thenExecute(() -> {
          sea.leave(player);
          serpent.discard();
        })
        .thenSucceed();
  }

  /** As for a crewmate who sails up to a fight, when the head has no path behind it yet. */
  @GameTest(environment = NIGHT, maxTicks = 100)
  public void aSerpentFirstSeenStandingHasItsBodyInTheWater(GameTestHelper helper) {
    Basin sea = new Basin(helper, 11, 30);
    Serpent serpent = still(sea, 6);
    helper
        .startSequence()
        .thenIdle(3)
        .thenExecute(() -> {
          SerpentPart[] parts = serpent.parts();
          for (int i = 0; i < parts.length; i++) {
            double up = parts[i].getBoundingBox().getCenter().y - sea.surface().y;
            helper.assertTrue(i < 7 || up < 0, "length " + i + " hangs in the air at " + up);
          }
          double neck = parts[0].getBoundingBox().getCenter().y - sea.surface().y;
          helper.assertTrue(neck > 3, "the neck holds the head up, not at " + neck);
          serpent.discard();
        })
        .thenSucceed();
  }

  @GameTest(environment = NIGHT, maxTicks = 600)
  public void givesUpInShallowsAndWhenTheCrewIsGone(GameTestHelper helper) {
    Basin sea = new Basin(helper, 5, 30);
    ServerPlayer player = sea.player();
    Serpent hunter = serpent(sea, 18, 0);
    helper
        .startSequence()
        .thenIdle(40)
        .thenExecute(() -> {
          helper.assertTrue(hunter.state() == State.CIRCLE, "it hunts in deep water");
          sea.level.setBlockAndUpdate(
              sea.middle.offset(0, -4, 12), Blocks.STONE.defaultBlockState());
        })
        .thenIdle(12)
        .thenExecute(
            () -> helper.assertTrue(hunter.state() == State.LEAVE, "it turns from a sandbank"))
        .thenWaitUntil(() -> helper.assertTrue(hunter.isRemoved(), "it is gone"))
        .thenExecute(() ->
            sea.level.setBlockAndUpdate(
                sea.middle.offset(0, -4, 12), Blocks.WATER.defaultBlockState()))
        .thenExecute(() -> {
          Serpent second = serpent(sea, 18, 0);
          helper
              .startSequence()
              .thenIdle(30)
              .thenExecute(() -> {
                helper.assertTrue(second.state() == State.CIRCLE, "it hunts the crew");
                sea.leave(player);
              })
              .thenIdle(12)
              .thenExecute(
                  () -> helper.assertTrue(second.state() == State.LEAVE, "it leaves an empty sea"))
              .thenWaitUntil(() -> helper.assertTrue(second.isRemoved(), "it is gone too"))
              .thenSucceed();
        });
  }

  @GameTest(environment = NIGHT, maxTicks = 400)
  public void theHuntIsOverWhenTheCrewSailsAwayAndReturns(GameTestHelper helper) {
    Basin sea = new Basin(helper, 13, 30);
    ServerPlayer player = sea.player();
    Serpent serpent = serpent(sea, 18, 0);
    helper
        .startSequence()
        .thenIdle(20)
        .thenExecute(() -> {
          helper.assertTrue(serpent.state() == State.CIRCLE, "it hunts the crew");
          sea.leave(player);
          sea.load(false);
        })
        .thenWaitUntil(() ->
            helper.assertFalse(
                sea.level.isPositionEntityTicking(serpent.blockPosition()), "the sea stands still"))
        .thenIdle(2)
        .thenExecute(() -> {
          helper.assertTrue(serpent.isRemoved(), "the hunt is over");
          sea.load(true);
        })
        .thenWaitUntil(() ->
            helper.assertTrue(
                sea.level.isPositionEntityTicking(sea.middle), "the crew is back at sea"))
        .thenIdle(5)
        .thenExecute(() ->
            helper.assertTrue(
                sea.level
                    .getEntities(SeaItems.SERPENT, new AABB(sea.middle).inflate(80), entity -> true)
                    .isEmpty(),
                "no serpent waited for them"))
        .thenSucceed();
  }

  @GameTest(environment = DAY, maxTicks = 100)
  public void leavesAtDaybreak(GameTestHelper helper) {
    Basin sea = new Basin(helper, 6, 30);
    sea.storm(0, 0);
    ServerPlayer player = sea.player();
    Serpent serpent = serpent(sea, 18, 0);
    helper
        .startSequence()
        .thenIdle(12)
        .thenExecute(() -> {
          helper.assertTrue(serpent.state() == State.LEAVE, "it does not hunt by day");
          serpent.discard();
          sea.leave(player);
        })
        .thenSucceed();
  }

  @GameTest(environment = NIGHT, maxTicks = 300)
  public void itsMeatAndScalesReachTheBoat(GameTestHelper helper) {
    Basin sea = new Basin(helper, 7, 30);
    ServerPlayer player = sea.player();
    AbstractBoat boat = sea.boat();
    player.startRiding(boat, true, false);
    Serpent serpent = serpent(sea, 14, 0);
    helper
        .startSequence()
        .thenIdle(30)
        .thenExecute(() ->
            serpent.hurtServer(sea.level, sea.level.damageSources().playerAttack(player), 999))
        .thenIdle(100)
        .thenExecute(() -> {
          helper.assertTrue(serpent.isRemoved(), "it sinks");
          List<ItemEntity> drops =
              sea.level.getEntities(
                  EntityType.ITEM, boat.getBoundingBox().inflate(1), item -> true);
          helper.assertTrue(
              drops.stream().anyMatch(item -> item.getItem().is(SeaItems.SERPENT_MEAT)),
              "meat lands in reach");
          helper.assertTrue(
              drops.stream().anyMatch(item -> item.getItem().is(SeaItems.SERPENT_SCALE)),
              "scales land in reach");
          drops.forEach(ItemEntity::discard);
          sea.leave(player);
          boat.discard();
        })
        .thenSucceed();
  }

  @GameTest
  public void theMeatIsAStrongMeal(GameTestHelper helper) {
    var player = helper.makeMockPlayer(GameType.SURVIVAL);
    new ItemStack(SeaItems.SERPENT_MEAT).finishUsingItem(helper.getLevel(), player);
    helper.assertValueEqual(
        23.0, player.getAttributeValue(Attributes.MAX_HEALTH), "health after raw meat");
    player.removeAllEffects();
    new ItemStack(SeaItems.COOKED_SERPENT_MEAT).finishUsingItem(helper.getLevel(), player);
    helper.assertValueEqual(
        30.0, player.getAttributeValue(Attributes.MAX_HEALTH), "health after cooked meat");
    helper.assertValueEqual(
        24000, player.getEffect(SeaItems.COOKED_MEAL).getDuration(), "ticks it lasts");
    helper.succeed();
  }

  @GameTest
  public void theMealsHaveIcons(GameTestHelper helper) {
    for (var meal : List.of(SeaItems.RAW_MEAL, SeaItems.COOKED_MEAL)) {
      String icon =
          meal.unwrapKey().orElseThrow().identifier().withPrefix("textures/mob_effect/").getPath();
      helper.assertTrue(
          SeaItems.class.getResource("/assets/mineheim_wilds/" + icon + ".png") != null,
          "missing " + icon);
    }
    helper.succeed();
  }

  @GameTest
  public void theShieldIsMendedWithScales(GameTestHelper helper) {
    ItemStack shield = new ItemStack(SeaItems.SCALE_SHIELD);
    helper.assertTrue(
        shield.isValidRepairItem(new ItemStack(SeaItems.SERPENT_SCALE)), "scales mend it");
    helper.assertTrue(
        shield.getMaxDamage() > new ItemStack(Items.SHIELD).getMaxDamage(),
        "it outlasts a plain shield");
    helper.succeed();
  }
}
