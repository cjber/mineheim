package dev.cjber.mineheimwilds.raid;

import com.mojang.brigadier.CommandDispatcher;
import dev.cjber.mineheimwilds.Danger;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.util.GoalUtils;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * Raids on a player's home. The tests that take time share the clock and the raids of the world, so
 * each runs alone, in an environment of its own.
 */
public final class RaidsGameTest {
  private static final String ALONE = "mineheim-wilds-gametest:raid_";
  private static final int DAY = 24000;
  private static final int NIGHT = 13000;

  @GameTest
  public void everyTierHasItsOwnRaid(GameTestHelper helper) {
    MinecraftServer server = helper.getLevel().getServer();
    for (Tier tier : Tier.values()) {
      RaidKind kind = RaidKind.of(tier);
      helper.assertTrue(kind != null, "a raid of " + tier);
      List<Integer> sizes = kind.waves().stream().map(RaidKind.Wave::size).toList();
      helper.assertValueEqual(3, sizes.size(), "waves of " + tier);
      helper.assertTrue(
          sizes.get(0) < sizes.get(1) && sizes.get(1) < sizes.get(2), "waves grow in " + tier);
      for (RaidKind.Wave wave : kind.waves()) {
        for (RaidKind.Member member : wave.members()) {
          helper.assertTrue(
              member.known() || !member.type().getNamespace().equals("minecraft"),
              member.type() + " exists");
          helper.assertFalse(member.type().getPath().contains("creeper"), "no creepers");
          if (member.known()) {
            assertUsesDoors(helper, member.type());
          }
        }
      }
      helper.assertTrue(
          server
              .reloadableRegistries()
              .lookup()
              .lookupOrThrow(Registries.LOOT_TABLE)
              .get(
                  ResourceKey.create(
                      Registries.LOOT_TABLE,
                      MineheimWilds.id("gameplay/raid/" + tier.getSerializedName())))
              .isPresent(),
          "spoils of " + tier);
    }
    helper.succeed();
  }

  /** One that does not would wait outside a closed door until dawn. */
  private static void assertUsesDoors(GameTestHelper helper, Identifier id) {
    EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
    Entity mob = type.create(helper.getLevel(), EntitySpawnReason.EVENT);
    helper.assertTrue(type.getWidth() < 1 && type.getHeight() < 2, id + " fits through a door");
    helper.assertTrue(
        GoalUtils.hasGroundPathNavigation((Mob) mob) && !(mob instanceof Slime),
        id + " walks up to a door");
  }

  @GameTest
  public void oneNightInFiveAndNeverTwoRunning(GameTestHelper helper) {
    Raids raids = new Raids();
    RandomSource random = RandomSource.create(7);
    int nights = 20000;
    int came = 0;
    boolean before = false;
    for (int night = 0; night < nights; night++) {
      boolean now = raids.raidersCome(night, random);
      helper.assertFalse(now && before, "raiders two nights running");
      if (now) {
        raids.came(night);
        came++;
      }
      before = now;
    }
    double share = (double) came / nights;
    helper.assertTrue(share > 0.19 && share < 0.21, "share of nights with a raid: " + share);
    helper.succeed();
  }

  @GameTest(environment = ALONE + "nightfall", maxTicks = 400)
  public void raidersComeOnlyToSomebodyAtHome(GameTestHelper helper) {
    Stage stage = new Stage(helper, 1);
    ServerLevel level = stage.level;
    ServerPlayer player = stage.player;
    MinecraftServer server = level.getServer();
    begin(helper, stage)
        .thenExecute(() -> {
          stage.forgetProgress();
          helper.assertValueEqual(0, raidNights(stage, 0), "raids before any boss is beaten");
          Progress.get(server).markDefeated(Tier.BLACK_FOREST);

          GameRules rules = level.getGameRules();
          rules.set(Raids.RULE, false, server);
          helper.assertValueEqual(0, raidNights(stage, 100), "raids with the rule off");
          rules.set(Raids.RULE, true, server);

          Difficulty difficulty = level.getDifficulty();
          server.setDifficulty(Difficulty.PEACEFUL, true);
          helper.assertValueEqual(0, raidNights(stage, 200), "raids in peaceful");
          server.setDifficulty(difficulty, true);

          player.snapTo(stage.bed.getX() + Raids.HOME + 2, stage.bed.getY(), stage.bed.getZ());
          helper.assertValueEqual(0, raidNights(stage, 300), "raids with nobody at home");
          player.snapTo(stage.bed.getX() + 1.5, stage.bed.getY(), stage.bed.getZ() + 0.5);

          player.setGameMode(GameType.CREATIVE);
          helper.assertValueEqual(0, raidNights(stage, 400), "raids on a player in creative");
          player.setGameMode(GameType.SURVIVAL);

          helper.assertTrue(raidNights(stage, 500) > 0, "raids on somebody at home");
          level.setBlock(stage.bed, Blocks.AIR.defaultBlockState(), 2);
          helper.assertValueEqual(0, raidNights(stage, 600), "raids once the bed is gone");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "waves", maxTicks = 4000)
  public void threeWavesThenSpoils(GameTestHelper helper) {
    Stage stage = new Stage(helper, 2);
    ServerLevel level = stage.level;
    long[] start = new long[1];
    GameTestSequence sequence =
        begin(helper, stage)
            .thenExecute(() -> {
              stage.clock(NIGHT);
              helper.assertTrue(
                  stage.raids().start(level, Tier.MEADOWS, stage.bed), "the raid starts");
              helper.assertTrue(
                  stage.raiders().isEmpty(), "nobody comes before the warning is over");
              start[0] = helper.getTick();
            });
    int[] sizes = {3, 4, 6};
    for (int i = 0; i < sizes.length; i++) {
      int wave = i + 1;
      int size = sizes[i];
      sequence
          .thenWaitUntil(() -> helper.assertValueEqual(wave, stage.raid().wave, "wave"))
          .thenExecute(() -> {
            helper.assertTrue(
                helper.getTick() - start[0] >= Raid.WARNING - 1, "fifteen seconds of warning");
            List<Mob> raiders = stage.raiders();
            helper.assertValueEqual(size, raiders.size(), "raiders in wave " + wave);
            for (Mob raider : raiders) {
              double distance = raider.distanceTo(stage.player);
              // The others stand up to 4 blocks across from the first.
              helper.assertTrue(
                  distance > Muster.NEAREST - 6 && distance < Muster.FARTHEST + 6,
                  "a raider " + distance + " blocks away");
              helper.assertTrue(
                  level.loadedAndEntityCanStandOn(raider.blockPosition().below(), raider)
                      && level.noCollision(raider),
                  "a raider on firm ground");
              helper.assertTrue(raider.isPersistenceRequired(), "raiders stay out of the mob cap");
            }
            raiders.forEach(raider -> raider.kill(level));
          })
          .thenIdle(25)
          .thenExecute(() ->
              helper.assertValueEqual(
                  wave == 3 ? 1 : 0, items(stage, Items.LIME_BANNER, 60), "raven banners"));
    }
    sequence
        .thenWaitUntil(() -> helper.assertTrue(stage.raids().active().isEmpty(), "the raid ends"))
        .thenExecute(() -> {
          int copper = items(stage, Items.RAW_COPPER, 6) + held(stage.player, Items.RAW_COPPER);
          helper.assertTrue(copper >= 6 && copper <= 10, "copper won: " + copper);
          helper.assertTrue(
              stage.player.totalExperience > 0
                  || !level
                      .getEntitiesOfClass(
                          ExperienceOrb.class, stage.player.getBoundingBox().inflate(8))
                      .isEmpty(),
              "experience won");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "dawn", maxTicks = 1200)
  public void dawnEndsARaidOnTwo(GameTestHelper helper) {
    Stage stage = new Stage(helper, 3);
    ServerLevel level = stage.level;
    stage.join();
    List<Mob> raiders = new ArrayList<>();
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(level, Tier.PLAINS, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> {
          raiders.addAll(stage.raiders());
          helper.assertValueEqual(
              8, raiders.size(), "raiders for two players instead of 5 for one");
          for (Mob raider : raiders) {
            helper.assertValueEqual(
                Tier.PLAINS, Danger.of(raider).tier(), "danger of a raider in any biome");
          }
          stage.clock(DAY);
        })
        .thenIdle(3)
        .thenExecute(() -> {
          helper.assertTrue(stage.raids().active().isEmpty(), "the raid is over at sunrise");
          helper.assertTrue(raiders.stream().allMatch(Mob::isRemoved), "no raider is left");
          helper.assertValueEqual(0, items(stage, Items.DIAMOND, 8), "spoils without a win");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "deserted", maxTicks = 3000)
  public void raidersLeaveAnEmptyHome(GameTestHelper helper) {
    Stage stage = new Stage(helper, 4);
    List<Mob> raiders = new ArrayList<>();
    long[] left = new long[1];
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.SWAMP, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> {
          raiders.addAll(stage.raiders());
          stage.player.snapTo(stage.bed.getX() + 200, stage.bed.getY(), stage.bed.getZ());
          left[0] = helper.getTick();
        })
        .thenIdle(100)
        .thenExecute(() ->
            helper.assertValueEqual(1, stage.raids().active().size(), "raids, for a short absence"))
        .thenWaitUntil(() -> helper.assertTrue(stage.raids().active().isEmpty(), "the raid ends"))
        .thenExecute(() -> {
          helper.assertTrue(helper.getTick() - left[0] >= Raid.GIVE_UP - 1, "after a minute");
          helper.assertTrue(raiders.stream().allMatch(Mob::isRemoved), "no raider is left");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "defeat", maxTicks = 1200)
  public void raidersLeaveWhenAllHaveFallen(GameTestHelper helper) {
    Stage stage = new Stage(helper, 5);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> stage.player.setHealth(0))
        .thenIdle(3)
        .thenExecute(() -> {
          helper.assertTrue(stage.raids().active().isEmpty(), "nobody waits at the bed");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "sleep", maxTicks = 400)
  public void nobodySleepsThroughARaid(GameTestHelper helper) {
    Stage stage = new Stage(helper, 6);
    ServerPlayer player = stage.player;
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().raidersCome(0, RandomSource.create());
        })
        // The sky darkens with the next tick.
        .thenIdle(2)
        .thenExecute(() -> {
          helper.assertTrue(
              player.startSleepInBed(stage.bed).right().isPresent(), "sleep on a quiet night");
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
          helper.assertFalse(player.isSleeping(), "the horn wakes everybody");
          helper.assertTrue(
              player.startSleepInBed(stage.bed).left().isPresent(), "no sleep during a raid");
          stage.raids().stop(stage.level);
          helper.assertTrue(
              player.startSleepInBed(stage.bed).right().isPresent(), "sleep after a raid");
          player.stopSleepInBed(true, true);

          stage.forgetProgress();
          Progress.get(stage.level.getServer()).markDefeated(Tier.MEADOWS);
          boolean came = false;
          for (int night = 10; night < 90 && !came; night++) {
            stage.clock((long) night * DAY + 12600);
            boolean slept = player.startSleepInBed(stage.bed).right().isPresent();
            came = !stage.raids().active().isEmpty();
            helper.assertTrue(slept != came, "in bed only when no raiders come");
            player.stopSleepInBed(true, true);
          }
          helper.assertTrue(came, "going to bed at once does not avoid every raid");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "wooden_door", maxTicks = 1200)
  public void raidersBreakAWoodenDoor(GameTestHelper helper) {
    Stage stage = new Stage(helper, 7);
    ServerLevel level = stage.level;
    BlockPos door = hut(stage, Blocks.OAK_DOOR);
    List<BlockState> walls = new ArrayList<>();
    begin(helper, stage)
        .thenExecute(() -> {
          walls.addAll(blocks(stage, door));
          besiege(stage, EntityType.VINDICATOR, door);
        })
        .thenWaitUntil(() -> {
          press(stage);
          helper.assertTrue(level.getBlockState(door).isAir(), "the door is broken");
        })
        .thenExecute(() -> {
          helper.assertValueEqual(walls, blocks(stage, door), "the rest of the hut");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "copper_door", maxTicks = 1200)
  public void raidersCannotBreakAnyOtherDoor(GameTestHelper helper) {
    Stage stage = new Stage(helper, 8);
    // Bare copper may weather into another block while the raiders are at it.
    BlockPos door = hut(stage, Blocks.WAXED_COPPER_DOOR);
    begin(helper, stage)
        .thenExecute(() -> besiege(stage, EntityType.ZOMBIE, door))
        .thenWaitUntil(() -> atTheDoor(helper, stage, door))
        .thenExecuteFor(400, () -> press(stage))
        .thenExecute(() -> {
          helper.assertTrue(
              stage.level.getBlockState(door).is(Blocks.WAXED_COPPER_DOOR),
              "the door still stands");
          stage.leave();
        })
        .thenSucceed();
  }

  /** Vanilla's goal takes away whatever stands there once its time is up. */
  @GameTest(environment = ALONE + "swapped_door", maxTicks = 1200)
  public void aDoorSwappedForAStrongerOneStands(GameTestHelper helper) {
    Stage stage = new Stage(helper, 16);
    BlockPos door = hut(stage, Blocks.OAK_DOOR);
    begin(helper, stage)
        .thenExecute(() -> besiege(stage, EntityType.VINDICATOR, door))
        .thenWaitUntil(() -> atTheDoor(helper, stage, door))
        // The door takes 240 ticks to break.
        .thenExecuteFor(200, () -> press(stage))
        .thenExecute(() -> {
          helper.assertTrue(
              stage.level.getBlockState(door).is(Blocks.OAK_DOOR), "the door is still breaking");
          place(stage, door, Blocks.IRON_DOOR);
        })
        .thenExecuteFor(400, () -> press(stage))
        .thenExecute(() -> {
          helper.assertTrue(
              stage.level.getBlockState(door).is(Blocks.IRON_DOOR), "the iron door still stands");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "stars", maxTicks = 400)
  public void starredRaidersFitThroughADoor(GameTestHelper helper) {
    Stage stage = new Stage(helper, 15);
    ServerLevel level = stage.level;
    BlockPos door = hut(stage, Blocks.OAK_DOOR);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(level, Tier.PLAINS, stage.bed);
          Mob husk = starred(stage, door.south(5));
          assertFits(helper, husk, "a husk");

          TagValueOutput saved =
              TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
          husk.save(saved);
          husk.discard();
          Mob loaded =
              (Mob)
                  EntityType.loadEntityRecursive(
                      saved.buildResult(), level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
          level.addFreshEntity(loaded);
          assertFits(helper, loaded, "a husk after a restart");

          Mob zombie = turn(loaded, EntityType.ZOMBIE);
          assertFits(helper, zombie, "the zombie it turns into");
          assertFits(helper, turn(zombie, EntityType.DROWNED), "the drowned it turns into");
        })
        .thenIdle(10)
        .thenExecute(() -> {
          var way = stage.raiders().getFirst().getNavigation().createPath(stage.player, 1);
          helper.assertTrue(way != null && way.canReach(), "a way through the door");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "stuck", maxTicks = 2400)
  public void aStuckRaiderIsBroughtBack(GameTestHelper helper) {
    Stage stage = new Stage(helper, 17);
    BlockPos cell = stage.bed.north(14);
    fill(stage, cell, Blocks.COBBLESTONE);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> {
          List<Mob> wave = stage.raiders();
          spawn(stage, EntityType.HUSK, cell);
          wave.forEach(Entity::discard);
        })
        .thenIdle(300)
        .thenExecute(() ->
            helper.assertTrue(
                stage.raiders().getFirst().blockPosition().closerThan(cell, 2), "walled in"))
        .thenWaitUntil(() ->
            helper.assertFalse(
                stage.raiders().getFirst().blockPosition().closerThan(cell, 2),
                "a raider is still walled in"))
        .thenExecute(() -> {
          fill(stage, cell, Blocks.AIR);
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "iron_door", maxTicks = 2400)
  public void raidersWaitAtADoorTheyCannotBreak(GameTestHelper helper) {
    Stage stage = new Stage(helper, 18);
    BlockPos door = hut(stage, Blocks.IRON_DOOR);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> {
          List<Mob> wave = stage.raiders();
          spawn(stage, EntityType.HUSK, door.south(5));
          wave.forEach(Entity::discard);
        })
        .thenIdle(200)
        .thenExecuteFor(
            1200,
            () ->
                helper.assertTrue(
                    stage.raiders().getFirst().blockPosition().closerThan(door, 16),
                    "a raider at the iron door"))
        .thenExecute(stage::leave)
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "window_sill", maxTicks = 400)
  public void raidersWalkAroundAWindowSill(GameTestHelper helper) {
    Stage stage = new Stage(helper, 12);
    BlockPos sill = stage.player.blockPosition().north(4);
    List<BlockPos> boards = List.of(sill.west(), sill, sill.east());
    begin(helper, stage)
        .thenExecute(() -> {
          BlockState board =
              Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP);
          boards.forEach(pos -> stage.level.setBlock(pos, board, 2));
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
          spawn(stage, EntityType.VINDICATOR, sill.north(6));
        })
        .thenWaitUntil(() -> {
          press(stage);
          helper.assertTrue(
              stage.raiders().getFirst().closerThan(stage.player, 2.5), "the raider is here");
        })
        .thenExecute(() -> {
          boards.forEach(pos -> stage.level.removeBlock(pos, false));
          stage.leave();
        })
        .thenSucceed();
  }

  /** A rider goes by the wits of its chicken, which sees a quarter as far as a raider must. */
  @GameTest(environment = ALONE + "on_foot", maxTicks = 400)
  public void raidersComeOnFoot(GameTestHelper helper) {
    Stage stage = new Stage(helper, 14);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
          for (EntityType<?> type : List.of(EntityType.ZOMBIE, EntityType.SPIDER)) {
            for (int i = 0; i < 1000; i++) {
              Mob raider = spawn(stage, type, stage.player.blockPosition().north(36));
              boolean alone = !raider.isPassenger() && !raider.isVehicle();
              raider.discard();
              helper.assertTrue(alone, type + " " + i + " comes on foot");
            }
          }
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "drowned", maxTicks = 400)
  public void theDrownedFindTheirWayOverLand(GameTestHelper helper) {
    Stage stage = new Stage(helper, 13);
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(stage.level, Tier.SWAMP, stage.bed);
          spawn(stage, EntityType.DROWNED, stage.player.blockPosition().north(36));
        })
        .thenIdle(10)
        .thenExecute(() -> {
          var way = stage.raiders().getFirst().getNavigation().createPath(stage.player, 1);
          helper.assertTrue(way != null && way.canReach(), "a way to the player");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "blocks", maxTicks = 400)
  public void raidersSpareFieldsEggsAndPots(GameTestHelper helper) {
    Stage stage = new Stage(helper, 9);
    ServerLevel level = stage.level;
    begin(helper, stage)
        .thenExecute(() -> {
          stage.raids().start(level, Tier.MEADOWS, stage.bed);
          Mob raider = spawn(stage, EntityType.VINDICATOR, stage.bed.north(6));
          Mob other = helper.spawn(EntityType.VINDICATOR, BlockPos.ZERO);
          helper.assertTrue(tramples(stage, other, Blocks.FARMLAND), "others trample fields");
          helper.assertFalse(tramples(stage, raider, Blocks.FARMLAND), "raiders do not");
          helper.assertTrue(tramples(stage, other, Blocks.TURTLE_EGG), "others crush eggs");
          helper.assertFalse(tramples(stage, raider, Blocks.TURTLE_EGG), "raiders do not");
          helper.assertTrue(shoots(stage, other), "arrows of others break pots");
          helper.assertFalse(shoots(stage, raider), "arrows of raiders do not");
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "command", maxTicks = 600)
  public void operatorsStartAndStopRaids(GameTestHelper helper) {
    Stage stage = new Stage(helper, 10);
    MinecraftServer server = stage.level.getServer();
    CommandDispatcher<CommandSourceStack> commands = server.getCommands().getDispatcher();
    CommandSourceStack anybody = stage.player.createCommandSourceStack();
    CommandSourceStack operator = anybody.withPermission(LevelBasedPermissionSet.GAMEMASTER);
    Difficulty difficulty = stage.level.getDifficulty();
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          helper.assertTrue(
              commands.parse("mineheim raid start swamp", anybody).getReader().canRead(),
              "other players cannot start a raid");
          server.getCommands().performPrefixedCommand(operator, "mineheim raid start swamp");
          helper.assertValueEqual(Tier.SWAMP, stage.raid().tier, "tier of the raid");
          server.getCommands().performPrefixedCommand(operator, "mineheim raid start plains");
          helper.assertValueEqual(Tier.SWAMP, stage.raid().tier, "the one raid of this home");
          server.getCommands().performPrefixedCommand(operator, "mineheim raid stop");
          helper.assertTrue(stage.raids().active().isEmpty(), "the raid is stopped");

          stage.raids().start(stage.level, Tier.SWAMP, stage.bed);
          server.setDifficulty(Difficulty.PEACEFUL, true);
        })
        .thenIdle(3)
        .thenExecute(() -> {
          helper.assertTrue(stage.raids().active().isEmpty(), "peaceful ends a raid");
          server.setDifficulty(difficulty, true);
          stage.leave();
        })
        .thenSucceed();
  }

  @GameTest(environment = ALONE + "restart", maxTicks = 1200)
  public void raidsOutliveARestart(GameTestHelper helper) {
    Stage stage = new Stage(helper, 11);
    ServerLevel level = stage.level;
    MinecraftServer server = level.getServer();
    Mob[] stray = new Mob[1];
    begin(helper, stage)
        .thenExecute(() -> {
          stage.clock(NIGHT);
          stage.raids().start(level, Tier.MOUNTAINS, stage.bed);
        })
        .thenWaitUntil(() -> helper.assertValueEqual(1, stage.raid().wave, "wave"))
        .thenExecute(() -> {
          Raid raid = stage.raid();
          Path folder = server.getWorldPath(LevelResource.ROOT).resolve("raids-test");
          try (SavedDataStorage before =
              new SavedDataStorage(folder, server.getFixerUpper(), server.registryAccess())) {
            before.computeIfAbsent(Raids.TYPE).active().clear();
            before.computeIfAbsent(Raids.TYPE).active().add(raid);
            before.computeIfAbsent(Raids.TYPE).setDirty();
            before.saveAndJoin();
          }
          try (SavedDataStorage after =
              new SavedDataStorage(folder, server.getFixerUpper(), server.registryAccess())) {
            Raid read = after.computeIfAbsent(Raids.TYPE).active().getFirst();
            helper.assertValueEqual(raid.id, read.id, "raid after a restart");
            helper.assertValueEqual(1, read.wave, "wave after a restart");
            helper.assertValueEqual(raid.raiders, read.raiders, "raiders after a restart");
          }
          // One whose raid ended while its chunk was not loaded.
          stray[0] =
              RaidMobs.spawn(
                  level, EntityType.STRAY, stage.bed.north(20), UUID.randomUUID(), Tier.MOUNTAINS);
        })
        .thenIdle(3)
        .thenExecute(() -> {
          helper.assertTrue(stray[0].isRemoved(), "raiders without a raid vanish");
          helper.assertValueEqual(4, stage.raiders().size(), "raiders of the raid");
          stage.leave();
        })
        .thenSucceed();
  }

  private static GameTestSequence begin(GameTestHelper helper, Stage stage) {
    return helper.startSequence().thenWaitUntil(stage::ready).thenExecute(stage::clear);
  }

  /** Lets 80 nights fall and counts those with a raid. */
  private static int raidNights(Stage stage, int first) {
    int raids = 0;
    for (int night = first; night < first + 80; night++) {
      stage.clock((long) night * DAY + NIGHT);
      stage.raids().nightfall(stage.level);
      raids += stage.raids().stop(stage.level);
    }
    return raids;
  }

  /** A stone hut around the player, and the place of its door. */
  private static BlockPos hut(Stage stage, Block kind) {
    BlockPos middle = stage.player.blockPosition().east(8);
    for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, 0, -2), middle.offset(2, 3, 2))) {
      boolean wall =
          Math.abs(pos.getX() - middle.getX()) == 2
              || Math.abs(pos.getZ() - middle.getZ()) == 2
              || pos.getY() == middle.getY() + 3;
      if (wall) {
        stage.level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 2);
      }
    }
    BlockPos door = middle.south(2);
    place(stage, door, kind);
    stage.player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() - 0.5);
    return door;
  }

  private static void place(Stage stage, BlockPos pos, Block door) {
    BlockState state = door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
    stage.level.setBlock(pos, state, 18);
    stage.level.setBlock(pos.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
  }

  private static void atTheDoor(GameTestHelper helper, Stage stage, BlockPos door) {
    press(stage);
    helper.assertTrue(
        stage.raiders().stream().anyMatch(mob -> door.closerToCenterThan(mob.position(), 2)),
        "a raider at the door");
  }

  private static List<BlockState> blocks(Stage stage, BlockPos door) {
    List<BlockState> blocks = new ArrayList<>();
    for (BlockPos pos : BlockPos.betweenClosed(door.offset(-3, 0, -6), door.offset(3, 5, 4))) {
      if (!pos.equals(door) && !pos.equals(door.above())) {
        blocks.add(stage.level.getBlockState(pos));
      }
    }
    return blocks;
  }

  private static void besiege(Stage stage, EntityType<?> type, BlockPos door) {
    stage.clock(NIGHT);
    stage.raids().start(stage.level, Tier.MEADOWS, stage.bed);
    spawn(stage, type, door.south(5));
  }

  private static Mob spawn(Stage stage, EntityType<?> type, BlockPos pos) {
    return RaidMobs.spawn(stage.level, type, pos, stage.raid().id, Tier.MEADOWS);
  }

  /** Spawns raiders until one has two stars. */
  private static Mob starred(Stage stage, BlockPos pos) {
    while (true) {
      Mob mob = RaidMobs.spawn(stage.level, EntityType.HUSK, pos, stage.raid().id, Tier.PLAINS);
      if (Danger.of(mob).stars() == 2 && !mob.isBaby()) {
        return mob;
      }
      mob.discard();
    }
  }

  private static Mob turn(Mob mob, EntityType<? extends Mob> type) {
    return mob.convertTo(type, ConversionParams.single(mob, true, true), turned -> {});
  }

  private static void assertFits(GameTestHelper helper, Mob mob, String what) {
    helper.assertTrue(
        mob.getScale() == 1, what + " is not made bigger, but has size " + mob.getScale());
    helper.assertValueEqual(2, Danger.of(mob).stars(), "stars of " + what);
    helper.assertTrue(mob.getMaxHealth() > 100, what + " has the health of its stars");
  }

  /** A cell for one mob, or the open ground it stood on. */
  private static void fill(Stage stage, BlockPos cell, Block block) {
    for (BlockPos pos : BlockPos.betweenClosed(cell.offset(-1, 0, -1), cell.offset(1, 2, 1))) {
      if (!pos.equals(cell) && !pos.equals(cell.above())) {
        stage.level.setBlock(pos, block.defaultBlockState(), 2);
      }
    }
  }

  private static void press(Stage stage) {
    stage.raiders().forEach(mob -> RaidMobs.direct(mob, List.of(stage.player), stage.bed));
  }

  private static boolean tramples(Stage stage, Mob mob, Block block) {
    BlockPos pos = stage.bed.east(12);
    stage.level.setBlock(pos.below(), Blocks.SAND.defaultBlockState(), 2);
    stage.level.setBlock(pos, block.defaultBlockState(), 2);
    for (int i = 0; i < 60; i++) {
      block.fallOn(stage.level, stage.level.getBlockState(pos), pos, mob, 10);
      if (!stage.level.getBlockState(pos).is(block)) {
        return true;
      }
    }
    return false;
  }

  private static boolean shoots(Stage stage, Mob archer) {
    Arrow arrow =
        new Arrow(stage.level, archer, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
    return arrow.mayInteract(stage.level, stage.bed);
  }

  private static int items(Stage stage, Item item, int range) {
    AABB area = AABB.ofSize(stage.bed.getCenter(), range * 2, 20, range * 2);
    return stage.level.getEntitiesOfClass(ItemEntity.class, area).stream()
        .map(ItemEntity::getItem)
        .filter(stack -> stack.is(item))
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  private static int held(ServerPlayer player, Item item) {
    return player.getInventory().countItem(item);
  }
}
