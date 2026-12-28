package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import dev.cjber.mineheimwilds.journey.AltarSite;
import dev.cjber.mineheimwilds.journey.Journey;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** The course of a fight: who takes part, how it ends, and what is left. */
public class BossFightGameTest {
  private static void tick(Arena arena, int ticks) {
    for (int i = 0; i < ticks; i++) {
      arena.tick();
    }
  }

  /** The health a boss loses to a blow, whatever hit it before. */
  private static float lost(BossMob boss, Arena arena, DamageSource source, float damage) {
    boss.setHealth(boss.getMaxHealth());
    boss.invulnerableTime = 0;
    boss.hurtServer(arena.level, source, damage);
    return boss.getMaxHealth() - boss.getHealth();
  }

  @GameTest
  public void eachExtraPlayerMakesItFortyPercentTougher(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.SOLBRAND);
      ServerPlayer player = arena.player(arena.at(0, 0, 4));
      DamageSource blow = arena.level.damageSources().playerAttack(player);
      tick(arena, 10);
      helper.assertValueEqual(Math.round(lost(boss, arena, blow, 154)), 154, "lost to one");
      arena.player(arena.at(3, 0, 4));
      tick(arena, 10);
      helper.assertValueEqual(Math.round(lost(boss, arena, blow, 154)), 110, "lost to two");
      arena.player(arena.at(-3, 0, 4));
      arena.player(arena.at(-6, 0, 4));
      tick(arena, 10);
      helper.assertValueEqual(Math.round(lost(boss, arena, blow, 154)), 70, "lost to four");
      helper.assertValueEqual(
          Math.round(lost(boss, arena, arena.level.damageSources().genericKill(), 154)),
          154,
          "lost to /kill");
      helper.assertValueEqual(
          Math.round(lost(boss, arena, arena.level.damageSources().fellOutOfWorld(), 154)),
          154,
          "lost to the void");
    }
    helper.succeed();
  }

  @GameTest
  public void itsBarGoesWhenItIsOutOfSight(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.SKOVHORN);
      Vec3 near = arena.at(0, 0, 4);
      ServerPlayer player = arena.player(near);
      arena.see(player);
      tick(arena, 10);
      helper.assertTrue(boss.bar.getPlayers().contains(player), "no bar near the boss");
      // The boss does not tick from here on, as when nobody is left near it.
      player.setPos(near.add(1000, 0, 0));
      arena.see(player);
      helper.assertTrue(boss.bar.getPlayers().isEmpty(), "the bar went along with the player");
      player.setPos(near);
      arena.see(player);
      tick(arena, 10);
      helper.assertTrue(boss.bar.getPlayers().contains(player), "no bar on the way back");
      boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
      helper.assertTrue(boss.bar.getPlayers().isEmpty(), "the bar outlasts an unloaded boss");
    }
    helper.succeed();
  }

  @GameTest
  public void itsHelpersFightWhomItFights(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.ROTVID);
      ServerPlayer first = arena.player(arena.at(0, 0, 0));
      boss.setTarget(first);
      BossMinion.call(arena.level, boss, Bosses.SAPLING, 2);
      ServerPlayer second = arena.player(arena.at(0, 0, 9));
      first.setPos(arena.at(100, 0, 0));
      tick(arena, 20);
      helper.assertTrue(boss.getTarget() == second, "the boss should turn to who is left");
      List<BossMinion> helpers = arena.all(BossMinion.class);
      helper.assertValueEqual(helpers.size(), 2, "helpers");
      for (BossMinion minion : helpers) {
        helper.assertTrue(minion.getTarget() == second, "a helper is after someone else");
      }
      second.setPos(arena.at(-100, 0, 0));
      tick(arena, 20);
      for (BossMinion minion : helpers) {
        helper.assertTrue(minion.getTarget() == null, "a helper is after someone out of reach");
      }
    }
    helper.succeed();
  }

  @GameTest
  public void theNextPackIsLongInComing(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.ISGRIM);
      Vec3 spot = arena.at(0, 0, 0);
      ServerPlayer player = arena.player(spot);
      boss.setTarget(player);
      boss.begin(Isgrim.HOWL);
      hold(arena, player, spot, Isgrim.HOWL.cooldown() + 100);
      List<BossMinion> wolves = arena.all(BossMinion.class);
      helper.assertValueEqual(wolves.size(), 2, "wolves");
      wolves.forEach(Entity::discard);
      for (int tick = 1; tick < Isgrim.HOWL.cooldown() - 10; tick++) {
        hold(arena, player, spot, 1);
        helper.assertTrue(
            boss.move() != Isgrim.HOWL, "it howls " + tick + " ticks after its last wolf fell");
      }
      for (int tick = 0; tick < 2400 && boss.move() != Isgrim.HOWL; tick++) {
        hold(arena, player, spot, 1);
      }
      helper.assertTrue(boss.move() == Isgrim.HOWL, "it never howls again");
    }
    helper.succeed();
  }

  /** The player stands their ground, whatever hits them. */
  private static void hold(Arena arena, ServerPlayer player, Vec3 spot, int ticks) {
    for (int i = 0; i < ticks; i++) {
      arena.tick();
      player.setHealth(player.getMaxHealth());
      player.snapTo(spot);
    }
  }

  @GameTest
  public void eachFighterGetsThreeSpoils(GameTestHelper helper) {
    // The test world is saved between runs, so start with no boss defeated, and put it back after.
    var saved = helper.getLevel().getServer().overworld().getDataStorage();
    Progress before = saved.computeIfAbsent(Progress.TYPE);
    saved.set(Progress.TYPE, Progress.TYPE.constructor().get());
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.ISGRIM);
      ServerPlayer player = arena.player(arena.at(0, 0, 4));
      arena.player(arena.at(3, 0, 4));
      tick(arena, 10);
      boss.hurtServer(arena.level, arena.level.damageSources().playerAttack(player), 100000);
      tick(arena, BossMob.DYING_TICKS);
      helper.assertTrue(boss.isRemoved(), "the body should be gone");
      int spoils =
          arena.all(ItemEntity.class).stream()
              .filter(item -> item.getItem().is(Boss.ISGRIM.spoil()))
              .mapToInt(item -> item.getItem().getCount())
              .sum();
      helper.assertValueEqual(spoils, 6, "spoils for two players");
      long trophies =
          arena.all(ItemEntity.class).stream()
              .filter(item -> item.getItem().is(Journey.trophy(Boss.ISGRIM).asItem()))
              .count();
      helper.assertValueEqual(trophies, 1L, "trophies");
      helper.assertTrue(
          Progress.get(arena.level.getServer()).defeated(Boss.ISGRIM.tier()),
          "the tier should count as defeated");
      helper.assertTrue(arena.boss(Boss.ISGRIM).isAlive(), "it can be called up and fought again");
    } finally {
      saved.set(Progress.TYPE, before);
    }
    helper.succeed();
  }

  @GameTest
  public void aFightThatGoesIntoACaveUnderTheAltarGoesOn(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos cave = helper.absolutePos(new BlockPos(1, 0, 1));
    BossMob boss = Bosses.summon(level, cave.above(70), Boss.ISGRIM, Vec3.atCenterOf(cave));
    boss.snapTo(Vec3.atBottomCenterOf(cave.above()));
    for (int tick = 0; tick < 100; tick++) {
      level.tickNonPassenger(boss);
      helper.assertFalse(boss.returning(), "it gave up under its altar");
    }
    boss.discard();
    helper.succeed();
  }

  @GameTest(maxTicks = 1400)
  public void leftAloneItWalksHomeAndHeals(GameTestHelper helper) {
    BlockPos altar = helper.absolutePos(new BlockPos(1, 0, 1));
    BossMob boss = Bosses.summon(helper.getLevel(), altar, Boss.SKOVHORN, Vec3.atCenterOf(altar));
    Vec3 away = helper.absoluteVec(new Vec3(7, 1, 7));
    boss.setPos(away);
    boss.setHealth(100);
    helper.runAfterDelay(
        560, () -> helper.assertValueEqual(boss.getHealth(), 100F, "health within half a minute"));
    helper.runAfterDelay(
        620, () -> helper.assertTrue(boss.returning(), "it should have given up by now"));
    helper.runAfterDelay(
        630,
        () ->
            helper.succeedWhen(() -> {
              helper.assertTrue(!boss.returning(), "still on its way");
              helper.assertValueEqual(boss.getHealth(), boss.getMaxHealth(), "health");
              helper.assertTrue(altar.closerToCenterThan(boss.position(), 6), "not at home");
              boss.discard();
            }));
  }

  @GameTest(environment = "mineheim_wilds_test:offering", maxTicks = 100)
  public void theWalkHomeTeleportPutsItOffTheStone(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos home = AltarSite.place(helper, Tier.MEADOWS, new ChunkPos(700, 700)).stone();
    BossMob boss = Bosses.summon(level, home, Boss.SKOVHORN, Vec3.atCenterOf(home));
    goHomeFromAPen(helper, boss, home);
    helper.assertTrue(
        boss.getY() > home.getY() - 1.1 && boss.getY() < home.getY() - 0.999,
        "teleported with feet at " + boss.getY() + " instead of the ring floor");
    helper.assertTrue(level.noCollision(boss), "the boss overlaps a block after returning home");
    boss.discard();
    helper.succeed();
  }

  @GameTest(environment = "mineheim_wilds_test:offering", maxTicks = 100)
  public void aRingThatWasBuiltShutDoesNotKeepItOnItsWay(GameTestHelper helper) {
    ServerLevel level = helper.getLevel();
    BlockPos home = AltarSite.place(helper, Tier.MEADOWS, new ChunkPos(900, 700)).stone();
    BossMob boss = Bosses.summon(level, home, Boss.SKOVHORN, Vec3.atCenterOf(home));
    BlockPos.betweenClosed(home.offset(-6, 1, -6), home.offset(6, 1, 6))
        .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
    goHomeFromAPen(helper, boss, home);
    boss.discard();
    helper.succeed();
  }

  private static void goHomeFromAPen(GameTestHelper helper, BossMob boss, BlockPos home) {
    ServerLevel level = helper.getLevel();
    // Led too far away and up in a pen, so that it cannot walk home.
    BlockPos far = home.offset(70, 40, 0);
    List<BlockPos> pen =
        BlockPos.betweenClosedStream(far.offset(-2, -1, -2), far.offset(2, 4, 2))
            .map(BlockPos::immutable)
            .filter(pos ->
                pos.getY() == far.getY() - 1
                    || Math.abs(pos.getX() - far.getX()) == 2
                    || Math.abs(pos.getZ() - far.getZ()) == 2)
            .toList();
    pen.forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
    boss.snapTo(Vec3.atBottomCenterOf(far));
    boolean returning = false;
    for (int tick = 0; tick < 600; tick++) {
      level.tickNonPassenger(boss);
      returning |= boss.returning();
      if (returning && !boss.returning()) {
        break;
      }
    }
    helper.assertTrue(returning, "the boss never set off home");
    helper.assertFalse(boss.returning(), "the boss is still returning");
    pen.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
  }

  @GameTest
  public void itOutlastsASaveInTheMiddleOfAFight(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.ROTVID);
      arena.player(arena.at(0, 0, 4));
      arena.player(arena.at(3, 0, 4));
      tick(arena, 10);
      boss.setHealth(200);
      boss.setPos(arena.at(5, 0, 5));
      var registries = arena.level.registryAccess();
      TagValueOutput saved =
          TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
      helper.assertTrue(boss.save(saved), "a boss is saved with its chunk");
      BossMob loaded = new Rotvid(Bosses.ROTVID, arena.level);
      loaded.load(
          TagValueInput.create(ProblemReporter.DISCARDING, registries, saved.buildResult()));
      helper.assertValueEqual(loaded.getHealth(), 200F, "health");
      helper.assertValueEqual(loaded.crowd(), 2, "players in the fight");
      helper.assertValueEqual(loaded.home(), arena.block(0, -1, -9), "home");
    }
    helper.succeed();
  }

  @GameTest
  public void aPillarOrAWallIsNoWayToWin(GameTestHelper helper) {
    for (Boss which : Boss.values()) {
      for (boolean pillar : new boolean[] {true, false}) {
        try (Arena arena = new Arena(helper)) {
          int feet = pillar ? 8 : 0;
          for (int y = 0; y < feet; y++) {
            arena.set(0, y, 2, Blocks.STONE);
          }
          if (!pillar) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
              arena.set(side.getStepX(), 0, 2 + side.getStepZ(), Blocks.STONE);
              arena.set(side.getStepX(), 1, 2 + side.getStepZ(), Blocks.STONE);
            }
            arena.set(0, 2, 2, Blocks.STONE);
          }
          BossMob boss = arena.boss(which);
          ServerPlayer player = arena.player(arena.at(0, feet, 2));
          String fight = which.id() + (pillar ? " with a pillar" : " with a wall");
          DamageSource arrow = arena.level.damageSources().playerAttack(player);
          boss.setHealth(boss.getMaxHealth() * 0.7F);
          boolean struck = false;
          for (int tick = 0; tick < 900 && !struck && !boss.returning(); tick++) {
            arena.tick();
            struck = player.getHealth() < player.getMaxHealth();
          }
          helper.assertTrue(struck || boss.returning(), fight + ": it lets the player be");
          if (!struck) {
            // It gave up, so all that was done to it has to be undone.
            helper.assertFalse(
                boss.hurtServer(arena.level, arrow, 50), fight + ": it is hurt on its way home");
            for (int tick = 0; tick < 700 && boss.returning(); tick++) {
              arena.tick();
            }
            helper.assertFalse(boss.returning(), fight + ": it never gets home");
            helper.assertValueEqual(
                boss.getHealth(), boss.getMaxHealth(), fight + ": health at home");
          }
        }
      }
    }
    helper.succeed();
  }

  @GameTest
  public void leavesDoNotStopIt(GameTestHelper helper) {
    for (Boss which : Boss.values()) {
      try (Arena arena = new Arena(helper)) {
        for (int x = -14; x <= 14; x++) {
          for (int y = 0; y < 6; y++) {
            arena.set(x, y, -4, Blocks.OAK_LEAVES);
            arena.set(x, y, -3, Blocks.OAK_LEAVES);
          }
        }
        BossMob boss = arena.boss(which);
        Vec3 spot = arena.at(0, 0, 9);
        ServerPlayer player = arena.player(spot);
        float health = boss.getHealth();
        boolean through = false;
        // Rotvid stops for a spell every few steps.
        for (int tick = 0; tick < 2400 && !through; tick++) {
          arena.tick();
          player.setHealth(player.getMaxHealth());
          // Its blows would push the player off the arena.
          player.snapTo(spot);
          through = boss.getZ() > arena.at(0, 0, -1).z;
        }
        helper.assertTrue(through, which.id() + " is stuck in the leaves");
        helper.assertValueEqual(boss.getHealth(), health, "health of " + which.id());
      }
    }
    helper.succeed();
  }
}
