package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.journey.Journey;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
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

  @GameTest
  public void eachExtraPlayerAddsFortyPercentHealth(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.SKOVHORN);
      arena.player(arena.at(0, 0, 4));
      tick(arena, 10);
      helper.assertValueEqual(boss.getMaxHealth(), 350F, "health for one player");
      boss.setHealth(175);
      arena.player(arena.at(3, 0, 4));
      arena.player(arena.at(-3, 0, 4));
      tick(arena, 10);
      helper.assertValueEqual(boss.getMaxHealth(), 630F, "health for three players");
      helper.assertValueEqual(boss.getHealth(), 315F, "health left when they joined");
    }
    helper.succeed();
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

  @GameTest(maxTicks = 1400)
  public void leftAloneItWalksHomeAndHeals(GameTestHelper helper) {
    BlockPos altar = helper.absolutePos(new BlockPos(1, 0, 1));
    BossMob boss = Bosses.summon(helper.getLevel(), altar, Boss.SKOVHORN);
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
      helper.assertValueEqual(loaded.getMaxHealth(), 588F, "health for two players");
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
          boolean answered = false;
          for (int tick = 0; tick < 900 && !answered; tick++) {
            arena.tick();
            answered = player.getHealth() < player.getMaxHealth() || boss.returning();
          }
          helper.assertTrue(
              answered,
              which.id()
                  + (pillar ? " let a player on a pillar be" : " let a walled in player be"));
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
        arena.player(arena.at(0, 0, 9));
        float health = boss.getHealth();
        boolean through = false;
        for (int tick = 0; tick < 900 && !through; tick++) {
          arena.tick();
          through = boss.getZ() > arena.at(0, 0, -1).z;
        }
        helper.assertTrue(through, which.id() + " is stuck in the leaves");
        helper.assertValueEqual(boss.getHealth(), health, "health of " + which.id());
      }
    }
    helper.succeed();
  }
}
