package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.Boss;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** The powers behind the trophies: one at a time, five minutes of use, then a long rest. */
public final class PowerGameTest {
  private static final BlockPos FEET = new BlockPos(2, 1, 2);
  private static final BlockPos TROPHY = new BlockPos(2, 2, 4);
  private static final BlockPos WALL = TROPHY.south();

  @GameTest
  public void aTrophyHangsOnAWallAndFallsWithIt(GameTestHelper helper) {
    BlockState trophy = Journey.trophy(Boss.ISGRIM).defaultBlockState();
    helper.assertFalse(
        trophy.canSurvive(helper.getLevel(), helper.absolutePos(TROPHY)), "it hangs in the air");
    hang(helper, Boss.ISGRIM);
    helper.assertBlockPresent(Journey.trophy(Boss.ISGRIM), TROPHY);
    helper.setBlock(WALL, Blocks.AIR);
    helper.assertBlockPresent(Blocks.AIR, TROPHY);
    helper.assertItemEntityPresent(Journey.trophy(Boss.ISGRIM).asItem(), TROPHY, 2);
    helper.succeed();
  }

  @GameTest
  public void anAttributeAnotherModDroppedIsMissedOnlyWithThatMod(GameTestHelper helper) {
    helper.assertTrue(Powers.missing("minecraft"::equals).isEmpty(), "without the other mods");
    helper.assertTrue(
        Powers.missing(mod -> true)
            .contains(Identifier.fromNamespaceAndPath("thermoo", "frost_resistance")),
        "with Thermoo but not its attribute");
    helper.succeed();
  }

  @GameTest
  public void aPowerLastsFiveMinutesAndRestsTwenty(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    Powers.call(player);
    helper.assertValueEqual(player.told(), "power.mineheim_wilds.none", "without a trophy");

    use(helper, player, Boss.SKOVHORN);
    helper.assertValueEqual(player.told(), "power.mineheim_wilds.taken", "at the trophy");
    helper.assertFalse(Powers.has(player, Boss.SKOVHORN), "taking a power already calls it");

    long now = helper.getLevel().getGameTime();
    Powers.call(player);
    helper.assertTrue(Powers.has(player, Boss.SKOVHORN), "calling the power starts it");
    Power power = Powers.held(player).orElseThrow();
    helper.assertTrue(power.active(now + 5 * 60 * 20 - 1), "active to the end of five minutes");
    helper.assertFalse(power.active(now + 5 * 60 * 20), "active after five minutes");
    helper.assertFalse(power.ready(now + 25 * 60 * 20 - 1), "ready before the rest is over");
    helper.assertTrue(power.ready(now + 25 * 60 * 20), "ready after twenty minutes of rest");

    ending(player, Boss.SKOVHORN, -1, 200);
    Powers.call(player);
    helper.assertValueEqual(player.told(), "power.mineheim_wilds.resting", "called in its rest");
    helper.assertFalse(Powers.has(player, Boss.SKOVHORN), "a resting power can be called");

    ending(player, Boss.SKOVHORN, -200, 0);
    Powers.call(player);
    helper.assertTrue(Powers.has(player, Boss.SKOVHORN), "a rested power can be called again");
    player.leave();
    helper.succeed();
  }

  @GameTest
  public void onlyOnePowerIsHeldAndSwappingSavesNoRest(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    use(helper, player, Boss.SKOVHORN);
    Powers.call(player);
    use(helper, player, Boss.ROTVID);
    helper.assertValueEqual(
        player.told(), "power.mineheim_wilds.still_active", "at a second trophy");
    helper.assertTrue(Powers.has(player, Boss.SKOVHORN), "the active power stays");

    ending(player, Boss.SKOVHORN, -1, 200);
    use(helper, player, Boss.ROTVID);
    helper.assertValueEqual(
        Powers.held(player).orElseThrow().boss(), Boss.ROTVID, "the power held now");
    player.told();
    Powers.call(player);
    helper.assertValueEqual(
        player.told(), "power.mineheim_wilds.resting", "called right after swapping");
    player.leave();
    helper.succeed();
  }

  @GameTest
  public void aPowerOutlastsARelog(GameTestHelper helper) {
    TestPlayer before = TestPlayer.join(helper, FEET);
    use(helper, before, Boss.MOSEKONG);
    Powers.call(before);
    var registries = helper.getLevel().registryAccess();
    TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
    before.saveWithoutId(saved);
    Power power = Powers.held(before).orElseThrow();
    before.leave();

    TestPlayer after = TestPlayer.join(helper, FEET);
    after.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved.buildResult()));
    helper.assertValueEqual(Powers.held(after).orElseThrow(), power, "the power after a relog");
    after.leave();
    helper.succeed();
  }

  @GameTest
  public void deathKeepsThePowerButEndsItsTime(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    use(helper, player, Boss.ROTVID);
    Powers.call(player);
    player.kill(helper.getLevel());
    long died = helper.getLevel().getGameTime();
    ServerPlayer again =
        helper
            .getLevel()
            .getServer()
            .getPlayerList()
            .respawn(player, false, Entity.RemovalReason.KILLED);
    Powers.refresh(again);
    Power kept = Powers.held(again).orElseThrow();
    helper.assertValueEqual(kept.boss(), Boss.ROTVID, "the power after death");
    helper.assertFalse(Powers.has(again, Boss.ROTVID), "it is still active after death");
    helper.assertValueEqual(kept.readyAt(), died + Power.REST_TICKS, "when it is rested");
    helper.assertValueEqual(again.getArmorValue(), 0, "armour after death");
    again.level().getServer().getPlayerList().remove(again);
    helper.succeed();
  }

  @GameTest
  public void theRootfatherDigsFasterAndArmoursUntilItEnds(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    double speed = player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
    use(helper, player, Boss.ROTVID);
    Powers.call(player);
    helper.assertValueEqual(
        player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), speed * 1.5, "digging speed");
    helper.assertValueEqual(player.getArmorValue(), 4, "armour");
    ending(player, Boss.ROTVID, 5, 100);
    helper.runAfterDelay(
        10,
        () -> {
          helper.assertValueEqual(
              player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), speed, "speed afterwards");
          helper.assertValueEqual(player.getArmorValue(), 0, "armour afterwards");
          helper.assertValueEqual(player.told(), "power.mineheim_wilds.ended", "the action bar");
          player.leave();
          helper.succeed();
        });
  }

  @GameTest
  public void theBogKingHalvesHitsButNotFalls(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, FEET.east());
    use(helper, player, Boss.MOSEKONG);
    float hit = lost(player, () -> strike(player, zombie, 8));
    float fall = lost(player, () -> fall(player, 8));
    Powers.call(player);
    helper.assertValueEqual(
        lost(player, () -> strike(player, zombie, 8)), hit / 2, "health lost to a hit");
    helper.assertValueEqual(lost(player, () -> fall(player, 8)), fall, "health lost to a fall");
    zombie.discard();
    player.leave();
    helper.succeed();
  }

  @GameTest
  public void theEmberGiantStandsInFireAndHitsHarder(GameTestHelper helper) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    ServerLevel level = helper.getLevel();
    double strength = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
    use(helper, player, Boss.SOLBRAND);
    helper.assertTrue(
        lost(player, () -> player.hurtServer(level, player.damageSources().lava(), 4)) > 0,
        "lava burns before the power is called");
    Powers.call(player);
    helper.assertValueEqual(
        lost(player, () -> player.hurtServer(level, player.damageSources().lava(), 4)),
        0F,
        "health lost to lava");
    helper.assertValueEqual(
        player.getAttributeValue(Attributes.ATTACK_DAMAGE), strength * 1.25, "attack damage");
    player.leave();
    helper.succeed();
  }

  @GameTest(environment = "mineheim_wilds_test:night")
  public void theGreatWolfNeverFreezesAndRunsAtNight(GameTestHelper helper) {
    wolf(helper, 1.2);
  }

  @GameTest(environment = "mineheim_wilds_test:day")
  public void theGreatWolfRunsNoFasterByDay(GameTestHelper helper) {
    wolf(helper, 1);
  }

  private static void wolf(GameTestHelper helper, double pace) {
    TestPlayer player = TestPlayer.join(helper, FEET);
    double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
    use(helper, player, Boss.ISGRIM);
    helper.assertTrue(player.canFreeze(), "anyone freezes without the power");
    player.setTicksFrozen(100);
    // The clock was set for this test, but the sky is that of the one before until the next tick.
    helper.getLevel().updateSkyBrightness();
    Powers.call(player);
    helper.runAfterDelay(
        5,
        () -> {
          helper.assertFalse(player.canFreeze(), "the power keeps the cold out");
          helper.assertValueEqual(player.getTicksFrozen(), 0, "ticks frozen");
          helper.assertValueEqual(
              player.getAttributeValue(Attributes.MOVEMENT_SPEED), speed * pace, "walking speed");
          player.leave();
          helper.succeed();
        });
  }

  private static void hang(GameTestHelper helper, Boss boss) {
    helper.setBlock(WALL, Blocks.STONE);
    helper.setBlock(
        TROPHY, Journey.trophy(boss).defaultBlockState().setValue(Trophy.FACING, Direction.NORTH));
  }

  private static void use(GameTestHelper helper, TestPlayer player, Boss boss) {
    hang(helper, boss);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    helper.useBlock(TROPHY, player);
  }

  /** Moves the power along to so many ticks before its end and before its rest is over. */
  private static void ending(TestPlayer player, Boss boss, int active, int rest) {
    long now = player.level().getGameTime();
    player.setAttached(Powers.POWER, new Power(boss.tier(), now + active, now + rest));
  }

  private static void strike(TestPlayer player, Zombie zombie, float damage) {
    player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), damage);
  }

  private static void fall(TestPlayer player, float damage) {
    player.hurtServer(player.level(), player.damageSources().fall(), damage);
  }

  private static float lost(TestPlayer player, Runnable harm) {
    player.setHealth(player.getMaxHealth());
    player.invulnerableTime = 0;
    harm.run();
    return player.getMaxHealth() - player.getHealth();
  }
}
