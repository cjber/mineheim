package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Every attack strikes when and where it is shown, and has an answer. */
public class BossMovesGameTest {
  /** The way a player gets out of an attack, starting a quarter of a second after its warning. */
  private enum Dodge {
    BACK,
    ASIDE,
    AROUND,
    JUMP
  }

  private static final int REACTION = 5;

  /** What turning round and getting up to speed costs a player who runs. */
  private static final int TURN = 3;

  /** To see an attack, press the key and wait the five ticks until a raised shield blocks. */
  private static final int SHIELD_UP = REACTION + 3 + 5;

  private static final double[] JUMP = {0.42, 0.75, 1, 1.17, 1.25, 1.25, 1.17, 1, 0.76, 0.45, 0.07};

  /**
   * @param distance how far the player stands in front of the boss
   * @param from the first tick at which it may hurt
   * @param to the last tick at which its first blow lands
   * @param shield whether a shield raised at the boss stops it
   */
  private record Attack(
      Boss boss, Move move, double distance, int from, int to, Dodge dodge, boolean shield) {
    @Override
    public String toString() {
      return boss.id() + " " + move.name();
    }
  }

  private static final List<Attack> ATTACKS =
      List.of(
          new Attack(Boss.SKOVHORN, Skovhorn.GORE, 2.5, 16, 16, Dodge.BACK, true),
          new Attack(Boss.SKOVHORN, Skovhorn.CHARGE, 8, 28, 36, Dodge.ASIDE, true),
          new Attack(Boss.SKOVHORN, Skovhorn.STOMP, 4, 24, 32, Dodge.JUMP, true),
          new Attack(Boss.SKOVHORN, Skovhorn.BOLT, 8, 46, 46, Dodge.ASIDE, false),
          new Attack(Boss.ROTVID, Rotvid.SWIPE, 2.3, 22, 22, Dodge.BACK, true),
          new Attack(Boss.ROTVID, Rotvid.SLAM, 4, 24, 24, Dodge.ASIDE, true),
          new Attack(Boss.ROTVID, Rotvid.ROOTS, 8, 36, 36, Dodge.ASIDE, false),
          new Attack(Boss.MOSEKONG, Mosekong.SLAM, 2.6, 22, 22, Dodge.BACK, true),
          new Attack(Boss.MOSEKONG, Mosekong.BACKHAND, 3, 16, 16, Dodge.BACK, true),
          new Attack(Boss.MOSEKONG, Mosekong.LEAP, 8, 32, 38, Dodge.ASIDE, true),
          new Attack(Boss.MOSEKONG, Mosekong.SPEW, 8, 44, 44, Dodge.BACK, false),
          new Attack(Boss.ISGRIM, Isgrim.BITE, 2.5, 17, 17, Dodge.BACK, true),
          new Attack(Boss.ISGRIM, Isgrim.LEAP, 8, 28, 34, Dodge.ASIDE, true),
          new Attack(Boss.ISGRIM, Isgrim.BREATH, 4, 20, 20, Dodge.AROUND, true),
          new Attack(Boss.SOLBRAND, Solbrand.SWEEP, 4, 18, 18, Dodge.BACK, true),
          new Attack(Boss.SOLBRAND, Solbrand.CLEAVE, 5, 26, 26, Dodge.ASIDE, true),
          new Attack(Boss.SOLBRAND, Solbrand.EMBERS, 10, 52, 52, Dodge.ASIDE, false),
          new Attack(Boss.SOLBRAND, Solbrand.PLUNGE, 3, 40, 40, Dodge.BACK, false));

  @GameTest
  public void everyAttackGivesTimeToReact(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      for (Boss which : Boss.values()) {
        for (Move move : arena.boss(which).moves()) {
          if (move.weight() > 0) {
            helper.assertTrue(
                move.windUp() >= SHIELD_UP * BossMob.FAST_PACE && move.windUp() <= 26,
                which.id() + " " + move.name() + " warns for " + move.windUp());
            helper.assertTrue(
                move == Rotvid.CALL
                    || move == Isgrim.HOWL
                    || ATTACKS.stream().anyMatch(attack -> attack.move() == move),
                which.id() + " " + move.name() + " is not tested");
          }
        }
      }
    }
    helper.succeed();
  }

  @GameTest
  public void attacksLandWhenAndWhereTheyAreShown(GameTestHelper helper) {
    for (Attack attack : ATTACKS) {
      try (Arena arena = new Arena(helper)) {
        BossMob boss = arena.boss(attack.boss());
        ServerPlayer player = arena.player(boss.position().add(0, 0, attack.distance()));
        boss.setTarget(player);
        boss.begin(attack.move());
        int landed = 0;
        for (int tick = 1; tick <= attack.to() && landed == 0; tick++) {
          arena.tick();
          landed = player.getHealth() < player.getMaxHealth() ? tick : 0;
        }
        helper.assertTrue(
            landed >= attack.from(),
            attack + " landed at " + landed + ", shown for " + attack.from() + "-" + attack.to());
      }
    }
    helper.succeed();
  }

  @GameTest
  public void aShieldStopsTheBlowsOfItsBody(GameTestHelper helper) {
    for (Attack attack : ATTACKS) {
      if (!attack.shield()) {
        continue;
      }
      try (Arena arena = new Arena(helper)) {
        BossMob boss = arena.boss(attack.boss());
        ServerPlayer player = arena.player(boss.position().add(0, 0, attack.distance()));
        arena.raiseShield(player);
        boss.setTarget(player);
        boss.begin(attack.move());
        for (int tick = 1; tick <= attack.to(); tick++) {
          arena.tick();
        }
        helper.assertTrue(
            player.getHealth() == player.getMaxHealth(), attack + " went through a shield");
        // Blocking Overhaul pushes whoever blocks by this much.
        helper.assertTrue(
            boss.getAttributeValue(Attributes.ATTACK_KNOCKBACK) == 0,
            attack + " pushes through a shield");
        helper.assertTrue(
            player.getOffhandItem().getDamageValue() > 0, attack + " never met the shield");
      }
    }
    helper.succeed();
  }

  /** The hits of a move on a player who stands still. */
  private static List<Float> hits(
      GameTestHelper helper, Boss which, Move move, double distance, boolean fast) {
    List<Float> hits = new ArrayList<>();
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(which);
      if (fast) {
        boss.setHealth(boss.getMaxHealth() * 0.4F);
      }
      Vec3 stood = boss.position().add(0, 0, distance);
      ServerPlayer player = arena.player(stood);
      boss.setTarget(player);
      boss.begin(move);
      while (boss.move() == move || !arena.all(Spell.class).isEmpty()) {
        if (boss.move() == move) {
          arena.tick();
        } else {
          // What it called up may strike after the move, but no other move may.
          arena.tickSpells();
        }
        if (player.getHealth() < player.getMaxHealth()) {
          hits.add(player.getMaxHealth() - player.getHealth());
        }
        player.setHealth(player.getMaxHealth());
        player.setTicksFrozen(0);
        player.setPos(stood);
        player.setOnGround(true);
      }
    }
    return hits;
  }

  @GameTest
  public void everyHitOfARowLands(GameTestHelper helper) {
    for (boolean fast : new boolean[] {false, true}) {
      String pace = fast ? " at the fast pace" : " at the calm pace";
      List<Float> breath = hits(helper, Boss.ISGRIM, Isgrim.BREATH, 4, fast);
      helper.assertValueEqual(
          breath, Collections.nCopies(4, breath.getFirst()), "hits of the breath" + pace);
      helper.assertValueEqual(
          hits(helper, Boss.ROTVID, Rotvid.ROOTS, 8, fast).size(), fast ? 4 : 3, "roots" + pace);
      helper.assertValueEqual(
          hits(helper, Boss.SKOVHORN, Skovhorn.STOMP, 4, fast).size(),
          fast ? 2 : 1,
          "rings" + pace);
      helper.assertValueEqual(
          hits(helper, Boss.SOLBRAND, Solbrand.SWEEP, 4, fast).size(),
          fast ? 2 : 1,
          "sweeps" + pace);
    }
    helper.succeed();
  }

  @GameTest
  public void theBogPoisonsWhoStaysInIt(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.MOSEKONG);
      Vec3 stood = arena.at(0, 0, 4);
      ServerPlayer player = arena.player(stood);
      Spell bog = Spell.cast(arena.level, boss, Spell.Kind.BOG, stood, null, 1);
      int hits = 0;
      while (!bog.isRemoved()) {
        arena.tickSpells();
        hits += player.getHealth() < player.getMaxHealth() ? 1 : 0;
        player.setHealth(player.getMaxHealth());
      }
      helper.assertValueEqual(hits, 5, "hits of the lump and its poison");
    }
    helper.succeed();
  }

  @GameTest
  public void aStepIsNoWayOutOfARing(GameTestHelper helper) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(Boss.SKOVHORN);
      arena.set(0, 0, -5, Blocks.STONE);
      ServerPlayer player = arena.player(arena.at(0, 1, -5));
      boss.setTarget(player);
      boss.begin(Skovhorn.STOMP);
      for (int tick = 0; tick < 32; tick++) {
        arena.tick();
      }
      helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the ring passed under them");
    }
    helper.succeed();
  }

  @GameTest
  public void aPlayerWhoMovesInTimeIsNotHit(GameTestHelper helper) {
    for (Attack attack : ATTACKS) {
      for (boolean fast : new boolean[] {false, true}) {
        dodge(helper, attack, fast);
      }
    }
    helper.succeed();
  }

  private static void dodge(GameTestHelper helper, Attack attack, boolean fast) {
    try (Arena arena = new Arena(helper)) {
      BossMob boss = arena.boss(attack.boss());
      if (fast) {
        boss.setHealth(boss.getMaxHealth() * 0.4F);
      }
      Vec3 stood = boss.position().add(0, 0, attack.distance());
      ServerPlayer player = arena.player(stood);
      boss.setTarget(player);
      boss.begin(attack.move());
      int air = -1;
      for (int tick = 1; tick <= attack.to() + 40; tick++) {
        double run = Math.max(0, tick - REACTION - TURN) * Arena.SPRINT;
        switch (attack.dodge()) {
          case BACK -> player.setPos(stood.add(0, 0, run));
          case ASIDE -> player.setPos(stood.add(run, 0, 0));
          case AROUND -> {
            Vec3 middle = stood.subtract(0, 0, attack.distance());
            float turned = (float) (run / attack.distance());
            player.setPos(middle.add(new Vec3(0, 0, attack.distance()).yRot(turned)));
          }
          case JUMP -> {
            if (air < 0 && ringNear(arena, player)) {
              air = 0;
            }
            player.setPos(stood.add(0, air < 0 ? 0 : JUMP[air++], 0));
            player.setOnGround(air < 0);
            air = air == JUMP.length ? -1 : air;
          }
        }
        // Stop before it goes on to its next move.
        if (boss.move() != null && boss.move() != attack.move() && boss.move().weight() > 0) {
          break;
        }
        arena.tick();
        helper.assertTrue(
            player.getHealth() == player.getMaxHealth(),
            attack + (fast ? " at its fast pace" : "") + " hit a player on the move at " + tick);
      }
    }
  }

  private static boolean ringNear(Arena arena, ServerPlayer player) {
    return arena.all(Spell.class).stream()
        .mapToDouble(ring ->
            player.position().subtract(ring.position()).horizontalDistance()
                - ring.kind().grown(ring.tickCount))
        .anyMatch(gap -> gap > 0 && gap < 1.5);
  }

  @GameTest
  public void noAttackChangesABlock(GameTestHelper helper) {
    for (Boss which : Boss.values()) {
      try (Arena arena = new Arena(helper)) {
        for (int x = -10; x <= 10; x += 4) {
          for (int z = -5; z <= 7; z += 4) {
            arena.set(x, 0, z, Blocks.SHORT_GRASS);
            arena.set(x + 1, 0, z, Blocks.TORCH);
            arena.set(x + 2, 0, z, Blocks.OAK_LEAVES);
            arena.set(x + 2, 1, z, Blocks.GLASS);
          }
        }
        var before = arena.blocks();
        BossMob boss = arena.boss(which);
        boss.setHealth(boss.getMaxHealth() * 0.4F);
        ServerPlayer player = arena.player(arena.at(0, 0, 0));
        for (Move move : boss.moves()) {
          boss.setPos(arena.at(0, 0, -9));
          boss.setTarget(player);
          boss.begin(move);
          for (int tick = 0; tick < 90; tick++) {
            player.setHealth(player.getMaxHealth());
            arena.tick();
          }
        }
        helper.assertTrue(
            before.equals(arena.blocks()), which.id() + " changed a block of the arena");
      }
    }
    helper.succeed();
  }
}
