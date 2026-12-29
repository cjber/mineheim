package dev.cjber.mineheim.capture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Fights the bosses in the real pack, at altars the world grew, with the gear a player has by then
 * and the keys a player presses. CAPTURE_PLAYTEST names the bosses, or is "all"; PLAYTEST_ROUNDS is
 * how often each player style fights each of them. It prints a line for each fight and writes every
 * tick of it to playtest/ in the run directory.
 */
@SuppressWarnings("UnstableApiUsage")
final class Playtest {
  /** Ticks a person takes to see what a boss is doing. */
  private static final int REACTION = 6;

  private static final int LONGEST = 6 * 60 * 20;

  private static final String HEALING = "mineheim_mead:healing_mead 3";
  private static final int DRINK = 40;

  /** How the player spends stamina. */
  private enum Style {
    /** Swings whenever a swing is ready. */
    EAGER,
    /** Steps back to recover when the bar runs low. */
    STEADY
  }

  private enum Foe {
    SKOVHORN("meadows", "leather 8", "stone_sword", "leather", 1, false, "air", ""),
    ROTVID("black_forest", "copper_ingot 8", "copper_sword", "copper", 2, false, "air", "MEADOWS"),
    MOSEKONG("swamp", "iron_ingot 8", "iron_sword", "iron", 1, false, HEALING, "BLACK_FOREST"),
    ISGRIM("mountains", "gold_ingot 8", "iron_sword", "iron", 3, true, HEALING, "SWAMP"),
    SOLBRAND("plains", "diamond 4", "diamond_sword", "diamond", 3, true, HEALING, "SWAMP");

    final String tier;
    final String offering;
    final String sword;
    final String armour;
    final int level;

    /** Whether the gear has been to an enchanting table. */
    final boolean enchanted;

    final String mead;

    /** The tier of the boss whose power is called for the fight, if one has fallen. */
    final String power;

    Foe(
        String tier,
        String offering,
        String sword,
        String armour,
        int level,
        boolean enchanted,
        String mead,
        String power) {
      this.tier = tier;
      this.offering = offering;
      this.sword = sword;
      this.armour = armour;
      this.level = level;
      this.enchanted = enchanted;
      this.mead = mead;
      this.power = power;
    }

    /** The item components of a piece of gear. */
    String made(String enchantment) {
      List<String> made = new ArrayList<>();
      if (level > 1) {
        made.add("mineheim_smithy:level=" + level);
      }
      if (enchanted) {
        made.add("enchantments={" + enchantment + ":2}");
      }
      return made.isEmpty() ? "" : "[" + String.join(",", made) + "]";
    }

    String id() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  private enum Key {
    FORWARD(options -> options.keyUp),
    BACK(options -> options.keyDown),
    SPRINT(options -> options.keySprint),
    JUMP(options -> options.keyJump),
    SHIELD(options -> options.keyUse);

    final Function<Options, KeyMapping> mapping;

    Key(Function<Options, KeyMapping> mapping) {
      this.mapping = mapping;
    }
  }

  /** What the player can see of the fight, and what their bars say. */
  private record Sight(
      Vec3 me,
      double speed,
      float health,
      float maxHealth,
      float stamina,
      float maxStamina,
      int deaths,
      boolean alive,
      Vec3 boss,
      double bossWidth,
      float bossHealth,
      float bossMaxHealth,
      String move,
      int windUp,
      Vec3 aim,
      int helpers,
      boolean helperNear,
      double ring,
      Vec3 mark) {
    double distance() {
      return boss.subtract(me).horizontalDistance() - bossWidth / 2;
    }
  }

  private final Captures captures;
  private final ClientGameTestContext context;
  private final TestServerContext server;
  private final TestInput input;
  private final Set<Key> held = EnumSet.noneOf(Key.class);

  /** Ticks spent walking at something in the way, and ticks left of going round it. */
  private int blocked;

  private int around;

  /** Ticks spent running at something in the way, and ticks left of running along it. */
  private int pinned;

  private int turned;

  private int side = 1;

  /** The way it runs from the marks on the ground, and ticks until it forgets it. */
  private Vec3 escape;

  private int marked;
  private Vec3 last = Vec3.ZERO;

  Playtest(Captures captures, ClientGameTestContext context, TestServerContext server) {
    this.captures = captures;
    this.context = context;
    this.server = server;
    this.input = context.getInput();
  }

  void run(String names) {
    int rounds = playtestRounds();
    captures.run("gamerule keep_inventory true", "time set 6000");
    // A fight is seen from close by, and every tick of it is drawn.
    context.runOnClient(
        mc -> {
          mc.options.renderDistance().set(6);
          mc.options.broadcastOptions();
        });
    List<String> known = Stream.of(Foe.values()).map(Foe::id).toList();
    if (!names.equals("all") && !known.containsAll(List.of(names.split(",")))) {
      throw new AssertionError(names + " is not all, nor some of " + known);
    }
    List<String> unbeaten = new ArrayList<>();
    for (Foe foe : Foe.values()) {
      if (!names.equals("all") && !List.of(names.split(",")).contains(foe.id())) {
        continue;
      }
      BlockPos altar =
          server.computeOnServer(
              s -> Captures.nearestAltar(s.overworld(), "mineheim_wilds:" + foe.tier + "_altar"));
      captures.run(
          "gamemode spectator @a",
          "tp @a %d %d %d".formatted(altar.getX(), altar.getY() + 20, altar.getZ()));
      captures.drawn();
      BlockPos stone =
          server.computeOnServer(
              s -> {
                // Far from the last altar the land may still be on its way.
                ChunkPos.rangeClosed(ChunkPos.containing(altar), 2)
                    .forEach(chunk -> s.overworld().getChunk(chunk.x(), chunk.z()));
                return Captures.offeringStone(s.overworld(), altar);
              });
      int won = 0;
      for (int round = 0; round < rounds; round++) {
        for (Style style : Style.values()) {
          // A new one each time, so that no footwork is left over from the last fight.
          won += new Playtest(captures, context, server).fight(foe, style, round, stone) ? 1 : 0;
        }
      }
      if (won == 0) {
        unbeaten.add(foe.id());
      }
    }
    if (!unbeaten.isEmpty()) {
      throw new AssertionError("never beaten: " + unbeaten);
    }
  }

  private static int playtestRounds() {
    String rounds = System.getenv("PLAYTEST_ROUNDS");
    return rounds == null || rounds.isEmpty() ? 1 : Integer.parseInt(rounds);
  }

  /** Fights once and says whether the player won. */
  private boolean fight(Foe foe, Style style, int round, BlockPos stone) {
    String name = foe.id() + "-" + style.name().toLowerCase(Locale.ROOT) + "-" + round;
    // South of the stone, where the way into the ring is.
    Vec3 stand = Vec3.atBottomCenterOf(stone).add(0, -1, 3);
    // What the last fight taught would make this one easier.
    for (String skill : List.of(
        "vitality", "strength", "toughness", "entity_reach", "walking_speed", "jump",
        "knockback_resistance", "fall_resistance")) {
      captures.run(
          "experienceskills set @a " + skill + " 0 levels",
          "experienceskills set @a " + skill + " 0 points");
    }
    captures.run(
        "gamemode survival @a",
        "clear @a",
        "effect clear @a",
        "effect give @a instant_health 1 10 true",
        "thermoo temperature set @a 0",
        "kill @e[type=item]",
        "item replace entity @a armor.head with " + foe.armour + "_helmet" + foe.made("protection"),
        "item replace entity @a armor.chest with " + foe.armour + "_chestplate" + foe.made("protection"),
        "item replace entity @a armor.legs with " + foe.armour + "_leggings" + foe.made("protection"),
        "item replace entity @a armor.feet with " + foe.armour + "_boots" + foe.made("protection"),
        "item replace entity @a weapon.offhand with shield",
        "item replace entity @a hotbar.0 with " + foe.sword + foe.made("sharpness"),
        "item replace entity @a hotbar.1 with cooked_beef 8",
        "item replace entity @a hotbar.2 with bread 8",
        "item replace entity @a hotbar.3 with baked_potato 8",
        "item replace entity @a hotbar.4 with " + foe.offering,
        "item replace entity @a hotbar.5 with " + foe.mead,
        "tp @a %s %s %s 180 40".formatted(stand.x, stand.y, stand.z));
    context.waitTicks(20);
    for (int slot = 1; slot <= 3; slot++) {
      captures.select(slot);
      input.holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
      context.waitTicks(10);
    }
    int filling = 0;
    Sight sight = see(foe);
    while (sight.stamina < sight.maxStamina && filling < 3000) {
      context.waitTick();
      filling++;
      sight = see(foe);
    }
    captures.run("effect give @a instant_health 1 10 true");
    callPower(foe.power);
    captures.select(4);
    face(Vec3.atCenterOf(stone));
    context.waitTicks(5);
    input.pressKey(options -> options.keyUse);
    context.waitTicks(3);
    sight = see(foe);
    if (!sight.alive) {
      throw new AssertionError(name + ": the offering called no boss");
    }
    double height = sight.boss.y - (stone.getY() - 1);
    double beside = sight.boss.subtract(Vec3.atBottomCenterOf(stone)).horizontalDistance();
    // Every fight gets the same look at the boss, though only the last is kept.
    face(sight.boss.add(0, 1.5, 0));
    context.waitTicks(20);
    captures.shot("risen-" + foe.id(), true);
    captures.select(0);
    Tally tally = new Tally();
    List<String> ticks = new ArrayList<>();
    ticks.add("tick,health,stamina,max_stamina,boss_health,distance,move,doing,x,z,boss_x,boss_z,helpers,y,boss_y");
    Random random = new Random(31L * round + style.ordinal());
    int deaths = sight.deaths;
    String move = "";
    int seen = 0;
    boolean shield = false;
    boolean resting = false;
    int meads = foe.mead.equals(HEALING) ? 3 : 0;
    int drinking = 0;
    int tick = 0;
    for (; tick < LONGEST; tick++) {
      sight = see(foe);
      if (!sight.alive || sight.deaths > deaths) {
        tally.count(sight);
        break;
      }
      if (sight.move.equals(move)) {
        seen++;
      } else {
        move = sight.move;
        seen = 0;
        // Most blows are met with the shield, some are run from.
        shield = random.nextInt(10) < 7;
      }
      if (style == Style.STEADY) {
        resting = resting ? sight.stamina < sight.maxStamina * 0.4 : sight.stamina < 2;
      }
      if (drinking == 0 && meads > 0 && move.isEmpty() && sight.health < sight.maxHealth * 0.45) {
        meads--;
        drinking = DRINK;
        captures.select(5);
      }
      String doing;
      if (context.computeOnClient(mc -> mc.player.isInWater())) {
        if (drinking > 0) {
          // One cut short is still whole, and is drunk ashore.
          meads =
              context.computeOnClient(mc -> {
                ItemStack left = mc.player.getInventory().getItem(5);
                return left.is(Items.GLASS_BOTTLE) ? 0 : left.getCount();
              });
          drinking = 0;
          captures.select(0);
        }
        // Out of the water first, back towards the altar.
        face(Vec3.atCenterOf(stone).add(0, Captures.EYE_HEIGHT, 0));
        hold(Key.FORWARD, Key.JUMP);
        doing = "swim back";
      } else if (drinking > 0) {
        face(sight.aim);
        hold(Key.BACK, Key.SHIELD);
        doing = "drink";
        if (--drinking == 0) {
          hold();
          captures.select(0);
        }
      } else {
        doing = act(sight, move, seen, shield, resting, tally);
      }
      tally.count(sight);
      ticks.add(
          "%d,%.1f,%.2f,%.0f,%.1f,%.1f,%s,%s,%.2f,%.2f,%.2f,%.2f,%d,%.2f,%.2f"
              .formatted(
                  tick,
                  sight.health,
                  sight.stamina,
                  sight.maxStamina,
                  sight.bossHealth,
                  sight.distance(),
                  move,
                  doing,
                  sight.me.x,
                  sight.me.z,
                  sight.boss.x,
                  sight.boss.z,
                  sight.helpers,
                  sight.me.y,
                  sight.boss.y));
      context.waitTick();
    }
    hold();
    String end = sight.deaths > deaths ? "died" : sight.alive ? "ran out of time" : "won";
    System.out.println(
        "PLAYTEST %s: %s after %d s, boss at %.0f%%, health low %.1f of %.0f; stamina: empty %d%% of the fight, average %.1f of %.0f, refused %d swings; hits %d; bar full %d s after eating; rose %.1f above the floor, %.1f from the stone"
            .formatted(
                name,
                end,
                tick / 20,
                sight.alive ? 100 * sight.bossHealth / sight.bossMaxHealth : 0,
                tally.lowest,
                tally.maxHealth,
                100 * tally.empty / Math.max(1, tally.ticks),
                tally.stamina / Math.max(1, tally.ticks),
                tally.maxStamina,
                tally.refused,
                tally.hits,
                filling / 20,
                height,
                beside));
    write(name, ticks);
    server.runOnServer(
        s -> {
          for (Entity entity : List.copyOf(around(s.overworld()))) {
            entity.discard();
          }
        });
    context.waitTicks(40);
    return end.equals("won");
  }

  /** Holds a fallen boss's power as if it had just been called, or none. */
  private void callPower(String tier) {
    server.runOnServer(
        s -> {
          ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
          player.removeAttached(Systems.powerType());
          if (tier.isEmpty()) {
            return;
          }
          try {
            Class<?> power = Class.forName("dev.cjber.mineheimwilds.journey.Power");
            Object of =
                Class.forName("dev.cjber.mineheimwilds.Tier").getMethod("valueOf", String.class).invoke(null, tier);
            long until = s.overworld().getGameTime() + power.getField("ACTIVE_TICKS").getInt(null);
            player.setAttached(
                Systems.powerType(),
                power.getConstructors()[0].newInstance(of, until, until + power.getField("REST_TICKS").getInt(null)));
          } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
          }
        });
  }

  private static final class Tally {
    int ticks;
    int empty;
    int refused;
    int hits;
    double stamina;
    float maxStamina;
    float lowest = Float.MAX_VALUE;
    float maxHealth;
    float bossHealth = Float.MAX_VALUE;

    void count(Sight sight) {
      ticks++;
      empty += sight.stamina <= 0 ? 1 : 0;
      stamina += Math.max(0, sight.stamina);
      maxStamina = Math.max(maxStamina, sight.maxStamina);
      maxHealth = Math.max(maxHealth, sight.maxHealth);
      lowest = Math.min(lowest, sight.health);
      hits += sight.bossHealth < bossHealth && bossHealth < Float.MAX_VALUE ? 1 : 0;
      bossHealth = sight.bossHealth;
    }
  }

  /** One tick of play: the first thing that applies, as a person would order them. */
  private String act(
      Sight sight, String move, int seen, boolean shield, boolean resting, Tally tally) {
    turned = Math.max(0, turned - 1);
    Vec3 away = sight.me.subtract(sight.boss).horizontal().normalize();
    Vec3 aside = away.yRot((float) Math.PI / 2);
    boolean noticed = seen >= REACTION;
    if (sight.ring > 0 && sight.ring < 2) {
      face(sight.aim);
      hold(Key.JUMP);
      return "jump";
    }
    if (sight.mark != null) {
      // One mark follows another to where the player stands, so it keeps running the same way.
      Vec3 out = sight.me.subtract(sight.mark).horizontal();
      if (escape == null || out.length() > 0.2 && out.dot(escape) < 0) {
        escape = out.length() < 0.2 ? aside : out.normalize();
      }
      marked = 20;
      run(sight, escape);
      return "leave the mark";
    }
    if (--marked < 0) {
      escape = null;
    }
    if (move.equals("charge") && noticed) {
      run(sight, aside);
      return "sidestep";
    }
    // A sweep may come twice, a breath goes on, and a leap has yet to land.
    boolean lasting = List.of("sweep", "breath", "leap").contains(move);
    boolean coming = !move.isEmpty() && sight.windUp > 0 && (lasting || seen <= sight.windUp + 2);
    if (coming && noticed && sight.distance() < 7 && !move.equals("roar") && !move.equals("stomp")) {
      // A long breath held off with the shield leaves its back to a wolf.
      if (shield && !(move.equals("breath") && sight.helperNear)) {
        // Its helpers may be nearer, but this blow is the one to stop.
        face(sight.boss.add(0, Captures.EYE_HEIGHT, 0));
        hold(Key.SHIELD);
        return "block";
      }
      // A trunk or a sword that comes down on a line is stepped out of, a breath is run around, and
      // a sweep is run from.
      run(sight, List.of("slam", "cleave", "breath").contains(move) ? aside : away);
      return "get clear";
    }
    face(sight.aim);
    if (resting && !(sight.helperNear && sight.stamina > 1)) {
      hold(sight.distance() < 6 ? new Key[] {Key.BACK} : new Key[0]);
      return "recover";
    }
    boolean inReach =
        context.computeOnClient(
            mc ->
                mc.hitResult instanceof EntityHitResult hit
                    && hit.getEntity() instanceof LivingEntity);
    if (inReach) {
      hold();
      if (context.computeOnClient(mc -> mc.player.getAttackStrengthScale(0)) >= 0.95f) {
        input.pressKey(options -> options.keyAttack);
        if (sight.stamina <= 0) {
          tally.refused++;
          return "swing refused";
        }
        return "swing";
      }
      return "wait for the swing";
    }
    if (around > 0) {
      around--;
      run(sight, aside);
      return "go round";
    }
    blocked = sight.speed < 0.02 ? blocked + 1 : 0;
    if (blocked > 8) {
      blocked = 0;
      around = 12;
    }
    if (sight.distance() > 5) {
      hold(Key.FORWARD, Key.SPRINT);
    } else {
      hold(Key.FORWARD);
    }
    return "close in";
  }

  private void run(Sight sight, Vec3 way) {
    // Against a pillar it turns along it.
    pinned = sight.speed < 0.12 ? pinned + 1 : Math.max(0, pinned - 1);
    if (pinned > 4) {
      pinned = 0;
      turned = 10;
      side = -side;
    }
    Vec3 clear = turned > 0 ? way.yRot(side * (float) Math.PI / 2) : way;
    face(sight.me.add(clear.scale(8)).add(0, Captures.EYE_HEIGHT, 0));
    hold(Key.FORWARD, Key.SPRINT);
  }

  /** Holds exactly these keys. */
  private void hold(Key... keys) {
    Set<Key> wanted = EnumSet.noneOf(Key.class);
    wanted.addAll(List.of(keys));
    for (Key key : Key.values()) {
      if (wanted.contains(key) && held.add(key)) {
        input.holdKey(key.mapping);
      } else if (!wanted.contains(key) && held.remove(key)) {
        input.releaseKey(key.mapping);
      }
    }
  }

  private void face(Vec3 at) {
    context.runOnClient(
        mc -> {
          Vec3 way = at.subtract(mc.player.getEyePosition());
          mc.player.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
          mc.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
  }

  private Sight see(Foe foe) {
    return server.computeOnServer(
        s -> {
          ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
          Vec3 me = player.position();
          LivingEntity boss = null;
          LivingEntity helper = null;
          int helpers = 0;
          double ring = -1;
          Vec3 mark = null;
          for (Entity entity : around(s.overworld())) {
            String id = EntityType.getKey(entity.getType()).getPath();
            if (id.equals(foe.id())) {
              boss = (LivingEntity) entity;
            } else if (id.equals("spell")) {
              Object kind = call(entity, "kind");
              double distance = entity.position().subtract(me).horizontalDistance();
              if (kind.toString().equals("RING")) {
                // It runs outwards half a block a tick, from one block.
                ring = distance - 1 - entity.tickCount * 0.5;
              } else if (entity.tickCount >= REACTION
                  && distance < (double) call(kind, "radius") + 0.6) {
                mark = entity.position();
              }
            } else if (entity instanceof LivingEntity living && living.isAlive()) {
              helpers++;
              if (living.distanceTo(player) < 3) {
                helper = living;
              }
            }
          }
          boolean alive = boss != null && boss.isAlive();
          Object move = alive ? call(boss, "move") : null;
          Vec3 at = alive ? boss.position() : me;
          LivingEntity target = helper != null ? helper : boss;
          double speed = me.subtract(last).horizontalDistance();
          last = me;
          return new Sight(
              me,
              speed,
              player.getHealth(),
              player.getMaxHealth(),
              (float) call(player, "staminaattributes$getStamina"),
              (float) call(player, "staminaattributes$getMaxStamina"),
              player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)),
              alive,
              at,
              alive ? boss.getBbWidth() : 0,
              alive ? boss.getHealth() : 0,
              alive ? boss.getMaxHealth() : 1,
              move == null ? "" : (String) call(move, "name"),
              move == null ? 0 : (int) call(move, "windUp"),
              alive
                  ? target
                      .position()
                      .add(0, Math.min(Captures.EYE_HEIGHT, target.getBbHeight() * 0.6), 0)
                  : me,
              helpers,
              helper != null,
              ring,
              mark);
        });
  }

  /** The bosses, their helpers and what they call up. */
  private static List<Entity> around(ServerLevel level) {
    List<Entity> found = new ArrayList<>();
    for (Entity entity : level.getAllEntities()) {
      if (EntityType.getKey(entity.getType()).getNamespace().equals("mineheim_wilds")) {
        found.add(entity);
      }
    }
    return found;
  }

  /** Reads what the pack's own mods know, which this project does not compile against. */
  private static Object call(Object on, String method) {
    try {
      return on.getClass().getMethod(method).invoke(on);
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private static void write(String name, List<String> ticks) {
    Path folder = FabricLoader.getInstance().getGameDir().resolve("playtest");
    try {
      Files.createDirectories(folder);
      Files.write(folder.resolve(name + ".csv"), ticks);
    } catch (IOException failure) {
      throw new java.io.UncheckedIOException(failure);
    }
  }
}
