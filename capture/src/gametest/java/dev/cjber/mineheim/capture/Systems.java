package dev.cjber.mineheim.capture;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Uses the pack's own systems with the keys and clicks a player has: powers, runes, portals, the
 * forge, the hand cart and a raid. Each prints whether it did what it should.
 */
@SuppressWarnings("UnstableApiUsage")
final class Systems {
  /** A floor in the sky, clear of trees and mobs. */
  private static final int X = 2950;
  private static final int Y = 150;
  private static final int Z = 1700;

  private static final int RAID_TICKS = 20 * 60 * 6;

  private final Captures captures;
  private final ClientGameTestContext context;
  private final TestServerContext server;
  private final TestInput input;
  private int failures;
  private List<String> only = List.of();
  private final Set<String> unknown = new HashSet<>();

  Systems(Captures captures, ClientGameTestContext context, TestServerContext server) {
    this.captures = captures;
    this.context = context;
    this.server = server;
    this.input = context.getInput();
  }

  /** Tries the systems named, or all of them. */
  void run(String names) {
    only = names.isEmpty() ? List.of() : List.of(names.split(","));
    unknown.addAll(only);
    captures.run(
        "gamerule keep_inventory true",
        "time set 6000",
        "tp @a %d %d %d".formatted(X, Y + 1, Z));
    context.waitTicks(60);
    captures.run(
        "fill %d %d %d %d %d %d stone".formatted(X - 4, Y, Z - 5, X + 40, Y, Z + 5),
        "gamemode survival @a");
    for (String boss : List.of("skovhorn", "rotvid", "mosekong", "isgrim", "solbrand")) {
      check("power of " + boss, () -> power(boss));
    }
    check("rune", this::rune);
    check("portals", this::portals);
    check("forge", this::forge);
    check("cart", this::cart);
    check("swim", this::swim);
    check("parry", this::parry);
    check("raid", this::raid);
    check("cold", this::cold);
    check("death", this::death);
    that(unknown.isEmpty(), "there is no system " + unknown);
    if (failures > 0) {
      throw new AssertionError(failures + " systems failed");
    }
  }

  private void check(String name, Runnable part) {
    if (!only.isEmpty() && only.stream().noneMatch(name::startsWith)) {
      return;
    }
    unknown.removeIf(name::startsWith);
    try {
      part.run();
      System.out.println("PLAYTEST " + name + ": works");
    } catch (RuntimeException | AssertionError failure) {
      failures++;
      System.out.println("PLAYTEST " + name + ": FAILED, " + failure);
      failure.printStackTrace();
      captures.shot("failed-" + name.replace(' ', '-'), true);
    }
    for (Key key : Key.values()) {
      input.releaseKey(key.code);
    }
    context.setScreen(() -> null);
    forgetPower();
    captures.run("clear @a", "effect give @a instant_health 1 10 true", "kill @e[type=item]");
    context.waitTicks(5);
  }

  private enum Key {
    FORWARD(GLFW.GLFW_KEY_W),
    BACK(GLFW.GLFW_KEY_S),
    JUMP(GLFW.GLFW_KEY_SPACE);

    final int code;

    Key(int code) {
      this.code = code;
    }
  }

  /** Hangs a boss's trophy, takes its power from it and calls it with B. */
  private void power(String boss) {
    captures.run(
        "fill %d %d %d %d %d %d stone".formatted(X - 1, Y + 1, Z - 2, X + 1, Y + 3, Z - 2),
        "setblock %d %d %d air".formatted(X, Y + 2, Z - 1),
        "item replace entity @a hotbar.0 with mineheim_wilds:" + boss + "_trophy",
        Captures.look(X + 0.5, Y + 1, Z + 1.5, X + 0.5, Y + 2.5, Z - 1));
    captures.select(0);
    context.waitTicks(10);
    input.pressKey(options -> options.keyUse);
    context.waitTicks(10);
    BlockPos hung = new BlockPos(X, Y + 2, Z - 1);
    that(blockAt(hung).equals("mineheim_wilds:" + boss + "_trophy"), "it hangs as " + blockAt(hung));
    input.pressKey(options -> options.keyUse);
    context.waitTicks(10);
    that(power().isPresent(), "the trophy gave no power");
    that(!active(), "the power was active before it was called");
    float plain = hit("cow", 8);
    float cost = attribute("staminaattributes:attacking_action_stamina_cost");
    double armour = attribute("minecraft:armor");
    double damage = attribute("minecraft:attack_damage");
    double frost = attribute("thermoo:frost_resistance");
    input.pressKey(GLFW.GLFW_KEY_B);
    context.waitTicks(25);
    that(active(), "B did not call the power");
    switch (boss) {
      case "skovhorn" ->
          that(
              attribute("staminaattributes:attacking_action_stamina_cost") < cost * 0.5,
              "a swing costs as much stamina as before");
      case "rotvid" -> that(attribute("minecraft:armor") == armour + 4, "no armour was added");
      case "mosekong" -> {
        float softened = hit("cow", 8);
        that(softened < plain * 0.7, "a hit took " + softened + " and before " + plain);
      }
      case "isgrim" ->
          that(attribute("thermoo:frost_resistance") > frost, "it does not keep the cold out");
      default -> {
        that(attribute("minecraft:attack_damage") > damage * 1.2, "it hits no harder");
        float before = health();
        captures.run("damage @p 6 minecraft:in_fire");
        context.waitTicks(5);
        that(health() >= before, "fire still burns");
      }
    }
    captures.run("setblock %d %d %d air".formatted(X, Y + 2, Z - 1));
  }

  /** What a hit from a mob takes. */
  private float hit(String mob, int amount) {
    captures.run(
        "effect give @a instant_health 1 10 true",
        "summon %s %d %d %d {NoAI:1b,Tags:[hitter]}".formatted(mob, X + 3, Y + 1, Z + 3));
    context.waitTicks(25);
    float before = health();
    captures.run(
        "damage @p %d minecraft:mob_attack by @e[tag=hitter,limit=1]".formatted(amount));
    context.waitTicks(2);
    float taken = before - health();
    captures.run("kill @e[tag=hitter]", "kill @e[type=item]");
    return taken;
  }

  private void rune() {
    Vec3 altar =
        Vec3.atCenterOf(
            server.computeOnServer(
                s -> Captures.nearestAltar(s.overworld(), "mineheim_wilds:meadows_altar")));
    captures.run(
        "item replace entity @a hotbar.0 with mineheim_wilds:carved_rune 2",
        Captures.look(X + 0.5, Y + 1, Z + 0.5, X + 10, Y + 6, Z));
    captures.select(0);
    context.waitTicks(5);
    input.pressKey(options -> options.keyUse);
    Vec3 start = null;
    Vec3 end = null;
    for (int tick = 0; tick < 1200 && (end == null || end.distanceTo(start) < 4); tick++) {
      context.waitTick();
      Vec3 now =
          server.computeOnServer(
              s -> {
                for (Entity entity : s.overworld().getAllEntities()) {
                  if (entity instanceof EyeOfEnder) {
                    return entity.position();
                  }
                }
                return null;
              });
      if (now != null) {
        start = start == null ? now : start;
        end = now;
      } else if (start != null) {
        break;
      }
    }
    that(start != null, "the rune never flew");
    Vec3 way = end.subtract(start).horizontal().normalize();
    double straight = way.dot(altar.subtract(start).horizontal().normalize());
    that(straight > 0.9, "it flew " + way + ", not towards the altar at " + altar);
  }

  /** Sets up two portals of one name, walks through, and tries again with iron. */
  private void portals() {
    String name = "Fjord";
    for (int x : new int[] {X + 8, X + 32}) {
      captures.run(
          "item replace entity @a hotbar.0 with mineheim_portals:wooden_portal",
          Captures.look(x - 2.5, Y + 1, Z + 0.5, x + 0.5, Y + 1, Z + 0.5));
      captures.select(0);
      context.waitTicks(20);
      input.pressKey(options -> options.keyUse);
      context.waitTicks(10);
      String screen = context.computeOnClient(mc -> String.valueOf(mc.screen));
      that(screen.contains("PortalNameScreen"), "no name was asked for at x " + x + ": " + screen);
      input.typeChars(name);
      input.pressKey(GLFW.GLFW_KEY_ENTER);
      context.waitTicks(10);
      that(context.computeOnClient(mc -> mc.screen == null), "Enter did not close the name screen");
    }
    double near = through();
    that(near < 4, "it led " + near + " blocks from the other portal");
    captures.run("item replace entity @a hotbar.0 with iron_ingot 3");
    double held = through();
    that(held > 15, "iron went through");
    captures.run("clear @a");
    double again = through();
    that(again < 4, "without the iron it no longer led through");
  }

  /** Walks into the first portal and says how far from the second that ends. */
  private double through() {
    captures.run(Captures.look(X + 5, Y + 1, Z + 0.5, X + 8.5, Y + 2, Z + 0.5));
    context.waitTicks(30);
    input.holdKeyFor(InputConstants.KEY_W, 30);
    context.waitTicks(20);
    return player(player -> player.position().distanceTo(new Vec3(X + 32.5, Y + 1, Z + 0.5)));
  }

  /** Repairs and raises a worn sword with the forge's own buttons. */
  private void forge() {
    captures.run(
        "setblock %d %d %d mineheim_smithy:forge".formatted(X, Y + 1, Z - 1),
        "item replace entity @a hotbar.0 with iron_sword[damage=120]",
        "item replace entity @a hotbar.1 with iron_ingot 9",
        Captures.look(X + 0.5, Y + 1, Z + 1.5, X + 0.5, Y + 1.8, Z - 0.5));
    captures.select(1);
    context.waitTicks(10);
    input.pressKey(options -> options.keyUse);
    context.waitTicks(10);
    that(
        context.computeOnClient(mc -> mc.screen instanceof AbstractContainerScreen<?>),
        "the forge did not open");
    clickSlot(slotOf("minecraft:iron_sword"));
    clickSlot(0);
    click("Repair");
    click("Upgrade");
    input.pressKey(GLFW.GLFW_KEY_ESCAPE);
    context.waitTicks(10);
    ItemStack sword =
        player(
            player -> {
              for (ItemStack stack : player.getInventory()) {
                if (id(stack).equals("minecraft:iron_sword")) {
                  return stack.copy();
                }
              }
              return ItemStack.EMPTY;
            });
    that(!sword.isEmpty(), "the sword did not come back");
    that(sword.getDamageValue() == 0, "it is still worn by " + sword.getDamageValue());
    String level =
        String.valueOf(
            sword.get(
                BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(
                    Identifier.parse("mineheim_smithy:level"))));
    that(level.equals("2"), "its level is " + level);
    int iron = count("minecraft:iron_ingot");
    that(iron == 7, "it left " + iron + " of 9 iron, not 7");
    captures.run("setblock %d %d %d air".formatted(X, Y + 1, Z - 1));
  }

  private int count(String item) {
    return player(
        player -> {
          int count = 0;
          for (ItemStack stack : player.getInventory()) {
            count += id(stack).equals(item) ? stack.getCount() : 0;
          }
          return count;
        });
  }

  private int slotOf(String item) {
    return context.computeOnClient(
        mc -> {
          for (Slot slot : ((AbstractContainerScreen<?>) mc.screen).getMenu().slots) {
            if (id(slot.getItem()).equals(item)) {
              return slot.index;
            }
          }
          throw new AssertionError("no " + item + " on the screen");
        });
  }

  private void clickSlot(int index) {
    double[] at =
        context.computeOnClient(
            mc -> {
              AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) mc.screen;
              Slot slot = screen.getMenu().getSlot(index);
              double scale = mc.getWindow().getGuiScale();
              return new double[] {
                (number(screen, "leftPos") + slot.x + 8) * scale,
                (number(screen, "topPos") + slot.y + 8) * scale
              };
            });
    input.setCursorPos(at[0], at[1]);
    context.waitTicks(2);
    input.pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    context.waitTicks(5);
  }

  private void click(String label) {
    double[] at =
        context.computeOnClient(
            mc -> {
              for (var child : mc.screen.children()) {
                if (child instanceof AbstractWidget button
                    && button.getMessage().getString().startsWith(label)) {
                  that(button.active, label + " cannot be pressed");
                  double scale = mc.getWindow().getGuiScale();
                  return new double[] {
                    (button.getX() + button.getWidth() / 2.0) * scale,
                    (button.getY() + button.getHeight() / 2.0) * scale
                  };
                }
              }
              return null;
            });
    that(at != null, "no button " + label);
    input.setCursorPos(at[0], at[1]);
    context.waitTicks(2);
    input.pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    context.waitTicks(5);
  }

  /** Hitches a hand cart with H, pulls it, lets it go and walks on without it. */
  private void cart() {
    captures.run(
        "fill %d %d %d %d %d %d air".formatted(X + 6, Y + 1, Z - 2, X + 34, Y + 4, Z + 2),
        "summon usefulcarts:hand_cart %d %d %s {Rotation:[90f,0f],WoodType:spruce}"
            .formatted(X + 34, Y + 1, Z + 0.5),
        Captures.look(X + 32, Y + 1, Z + 0.5, X, Y + 2, Z + 0.5));
    context.waitTicks(20);
    double from = cartX();
    input.pressKey(GLFW.GLFW_KEY_H);
    context.waitTicks(10);
    input.holdKeyFor(InputConstants.KEY_W, 60);
    context.waitTicks(20);
    double pulled = cartX();
    double me = player(player -> player.getX());
    that(from - pulled > 4, "it moved " + (from - pulled) + " blocks behind the player");
    that(Math.abs(pulled - me) < 5, "it is " + (pulled - me) + " blocks behind");
    input.pressKey(GLFW.GLFW_KEY_H);
    context.waitTicks(10);
    input.holdKeyFor(InputConstants.KEY_W, 40);
    context.waitTicks(10);
    that(Math.abs(cartX() - pulled) < 1, "it still follows after H let it go");
    captures.run("kill @e[type=usefulcarts:hand_cart]");
  }

  /** Meets one hit with a shield just raised, and one with a shield long up. */
  private void parry() {
    for (String shield : List.of("minecraft:shield", "mineheim_wilds:scale_shield")) {
      captures.run("item replace entity @a weapon.offhand with " + shield);
      parryWith(shield);
    }
  }

  private void parryWith(String shield) {
    captures.run(
        Captures.look(X + 0.5, Y + 1, Z + 0.5, X + 10, Y + 2.6, Z + 0.5));
    Blocked parried = block(8);
    Blocked blocked = block(40);
    System.out.println("PLAYTEST parry with " + shield + ": " + parried + ", and a plain block " + blocked);
    that(blocked.damage == 0 && parried.damage == 0, "the hit came through");
    that(parried.next <= blocked.next + 0.01, "a parry adds its hit to the next one");
    that(blocked.stamina > 0.5 && parried.stamina == 0, "a parry costs as much as a block");
    that(blocked.push > 0.1, "a block does not push back");
    that(
        Math.abs(parried.push - blocked.push * 2) < 0.1,
        "a parry does not push twice as far as a block");
  }

  private record Blocked(float damage, float stamina, double push, float next) {}

  private Blocked block(int raisedFor) {
    captures.run(
        "effect give @a instant_health 1 10 true",
        // One with a star hits harder, so its stars are not left to chance.
        ("summon zombie %s %d %s {Tags:[hitter],attributes:[{id:movement_speed,base:0}],"
                + "\"fabric:attachments\":{\"mineheim_wilds:danger\":{tier:\"black_forest\",stars:0}}}")
            .formatted(X + 3.5, Y + 1, Z + 0.5));
    // The bar refills, and the last hit no longer shields from this one.
    context.waitTicks(100);
    input.holdKey(options -> options.keyUse);
    context.waitTicks(raisedFor);
    Blocked result =
        player(
            player -> {
              Mob zombie =
                  player
                      .level()
                      .getEntitiesOfClass(
                          Mob.class,
                          player.getBoundingBox().inflate(6),
                          mob -> mob.entityTags().contains("hitter"))
                      .getFirst();
              zombie.setDeltaMovement(Vec3.ZERO);
              float health = player.getHealth();
              float stamina = stamina(player);
              player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), 4);
              float damage = health - player.getHealth();
              float cost = stamina - stamina(player);
              double push = zombie.getDeltaMovement().horizontalDistance();
              // What the parry took must not come back with a hit from behind.
              player.stopUsingItem();
              float left = player.getHealth();
              player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), 6);
              return new Blocked(damage, cost, push, left - player.getHealth());
            });
    input.releaseKey(options -> options.keyUse);
    captures.run("kill @e[tag=hitter]");
    return result;
  }

  private static float stamina(ServerPlayer player) {
    try {
      return (float)
          player.getClass().getMethod("staminaattributes$getStamina").invoke(player);
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  /** Swims back and forth for half a minute, far longer than the stamina bar lasts. */
  private void swim() {
    captures.run(
        "fill %d %d %d %d %d %d glass".formatted(X + 5, Y, Z - 3, X + 35, Y + 8, Z + 3),
        "fill %d %d %d %d %d %d water".formatted(X + 6, Y + 1, Z - 2, X + 34, Y + 7, Z + 2),
        "fill %d %d %d %d %d %d air".formatted(X + 5, Y + 8, Z - 3, X + 35, Y + 8, Z + 3));
    captures.run(Captures.look(X + 8, Y + 7, Z + 0.5, X + 34, Y + 8.6, Z + 0.5));
    context.waitTicks(20);
    float before = health();
    int air = Integer.MAX_VALUE;
    float stamina = Float.MAX_VALUE;
    input.holdKey(Key.JUMP.code);
    input.holdKey(Key.FORWARD.code);
    for (int tick = 0; tick < 600; tick++) {
      if (tick % 100 == 99) {
        face(player(player -> new Vec3(farEnd(player), player.getEyeY(), Z + 0.5)));
      }
      context.waitTick();
      air = Math.min(air, player(player -> player.getAirSupply()));
      stamina = Math.min(stamina, player(Systems::stamina));
    }
    that(stamina <= 0, "the bar never emptied, so this shows nothing");
    that(player(player -> player.isInWater()), "it left the pool, so this shows nothing");
    float after = health();
    captures.run(
        "fill %d %d %d %d %d %d air".formatted(X + 5, Y + 1, Z - 3, X + 35, Y + 8, Z + 3));
    System.out.println("PLAYTEST swim: least air " + air + " of 300, health " + before + " to " + after);
    // Two thirds of the breath is five seconds under.
    that(air >= 200 && after >= before, "it sank with the key to swim up held");
  }

  /** Dies time and again, which costs a little of each skill and may cost no more than that. */
  private void death() {
    captures.run(
        "gamerule keep_inventory false",
        "gamerule immediate_respawn true",
        "tp @a %d %d %d".formatted(X, Y + 1, Z),
        "experienceskills set @a vitality 40 levels");
    context.waitTicks(20);
    float before = player(ServerPlayer::getMaxHealth);
    that(before >= 28, "vitality gave only " + before + " health");
    int deaths = player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)));
    for (int death = 1; death <= 10; death++) {
      // Nothing hurts a player whose screen is still loading from the last death.
      for (int tick = 0;
          tick < 400 && !player(player -> player.isAlive() && player.connection.hasClientLoaded());
          tick++) {
        context.waitTick();
      }
      captures.run("kill @a");
      context.waitTicks(60);
      that(
          player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)))
                  == deaths + death
              && player(ServerPlayer::isAlive),
          "death " + death + " did not bring the player back");
      float server = player(ServerPlayer::getMaxHealth);
      float client = context.computeOnClient(mc -> mc.player.getMaxHealth());
      System.out.println(
          "PLAYTEST death %d: most health %.1f, was %.1f, and %.1f on screen"
              .formatted(death, server, before, client));
      that(server > before * 0.9, "death " + death + " took the vitality");
      that(Math.abs(server - client) < 0.01, "death " + death + " left the wrong hearts on screen");
      before = server;
    }
    captures.run("gamerule keep_inventory true");
  }

  /**
   * Stands on a frozen peak at midnight, the coldest place in the pack, and times how long the cold
   * leaves a player. Someone caught out in iron needs time to turn back, and fur has to last.
   */
  private void cold() {
    BlockPos peak =
        server.computeOnServer(
            s ->
                s.overworld()
                    .findClosestBiome3d(
                        biome -> biome.is(Biomes.FROZEN_PEAKS) || biome.is(Biomes.JAGGED_PEAKS),
                        new BlockPos(X, 150, Z), 6400, 64, 64)
                    .getFirst());
    context.runOnClient(
        mc -> {
          mc.options.renderDistance().set(6);
          mc.options.broadcastOptions();
        });
    captures.run(
        "gamerule spawn_monsters false",
        "gamemode spectator @a",
        "tp @a %d %d %d".formatted(peak.getX(), 250, peak.getZ()));
    captures.drawn();
    int y =
        server.computeOnServer(
            s ->
                s.overworld()
                    .getHeight(Heightmap.Types.MOTION_BLOCKING, peak.getX(), peak.getZ()));
    BlockPos ground = new BlockPos(peak.getX(), y, peak.getZ());
    Cold iron = stand(ground, "iron", false);
    Cold fur = stand(ground, "frostiful:fur", false);
    // Water takes the warmth out of fur.
    Cold wet = stand(ground, "frostiful:fur", true);
    captures.run("gamerule spawn_monsters true", "time set 6000", "thermoo temperature set @a 0");
    that(Math.min(iron.frozen, iron.dead) >= 60 * 20, "iron froze through within a minute");
    that(Math.min(wet.frozen, wet.dead) >= 30 * 20, "a wet player froze through within half a minute");
    that(iron.frozen < COLD_TICKS, "iron never froze through");
    that(fur.shivers > iron.shivers, "fur was no better than iron");
    that(wet.shivers < fur.shivers, "wet fur was as warm as dry fur");
  }

  /** Ticks until each, or the length of the test when it never came. */
  private record Cold(int shivers, int frozen, int dead) {}

  private static final int COLD_TICKS = 20 * 60 * 5;

  private static String seconds(int ticks) {
    return ticks >= COLD_TICKS ? "never" : ticks / 20 + " s";
  }

  private Cold stand(BlockPos ground, String armour, boolean wet) {
    // Whoever froze before is back at the world's spawn, and only loaded land can be built on.
    for (int tick = 0; tick < 200 && !player(ServerPlayer::isAlive); tick++) {
      context.waitTick();
    }
    captures.run(
        "gamemode spectator @a",
        "tp @a %d %d %d".formatted(ground.getX(), ground.getY() + 20, ground.getZ()));
    captures.drawn();
    captures.run(
        "gamemode survival @a",
        "clear @a",
        "effect clear @a",
        "effect give @a instant_health 1 10 true",
        "time set 18000",
        "fill %d %d %d %d %d %d stone"
            .formatted(
                ground.getX() - 1, ground.getY(), ground.getZ() - 1,
                ground.getX() + 1, ground.getY(), ground.getZ() + 1),
        "setblock %d %d %d %s"
            .formatted(
                // Open water would turn to ice up here.
                ground.getX(), ground.getY(), ground.getZ(), wet ? "water_cauldron[level=3]" : "stone"),
        "item replace entity @a armor.head with " + armour + "_helmet",
        "item replace entity @a armor.chest with " + armour + "_chestplate",
        "item replace entity @a armor.legs with " + armour + "_leggings",
        "item replace entity @a armor.feet with " + armour + "_boots",
        "tp @a %d %d %d".formatted(ground.getX(), ground.getY() + 1, ground.getZ()),
        "thermoo temperature set @a 0");
    // Dry from whatever came before.
    player(
        player -> {
          try {
            return player.getClass().getMethod("thermoo$setWetTicks", int.class).invoke(player, 0);
          } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
          }
        });
    int deaths = player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)));
    int shivers = COLD_TICKS;
    int frozen = COLD_TICKS;
    int dead = COLD_TICKS;
    for (int tick = 0; tick < COLD_TICKS && dead == COLD_TICKS; tick++) {
      context.waitTick();
      if (player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS))) > deaths) {
        dead = tick;
      }
      float scale = player(Systems::warmth);
      if (scale <= -0.51F) {
        shivers = Math.min(shivers, tick);
      }
      if (scale <= -0.99F) {
        frozen = Math.min(frozen, tick);
      }
      if (tick == 100) {
        System.out.println("PLAYTEST cold state: " + player(Systems::chill));
        that(
            player(ServerPlayer::position).closerThan(Vec3.atCenterOf(ground), 4),
            "the player is not on the peak");
        that(wet == player(Systems::soaked), "the player is not " + (wet ? "wet" : "dry"));
      }
    }
    System.out.println(
        "PLAYTEST cold on a frozen peak at midnight in %s%s: shivers after %s, full frost after %s, dead after %s"
            .formatted(armour, wet ? ", in water" : "", seconds(shivers), seconds(frozen), seconds(dead)));
    return new Cold(shivers, frozen, dead);
  }

  /** From 1 for scorched to -1 for frozen through. */
  static float warmth(ServerPlayer player) {
    try {
      return (float) player.getClass().getMethod("thermoo$getTemperatureScale").invoke(player);
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private static boolean soaked(ServerPlayer player) {
    try {
      return (boolean) player.getClass().getMethod("thermoo$isWet").invoke(player);
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private static String chill(ServerPlayer player) {
    try {
      return "alive %s at %s in %s, touching water %s, wet %s, cold resistance %s, to the weather %s"
          .formatted(
              player.isAlive(),
              player.position(),
              player.getInBlockState(),
              player.isInWater(),
              player.getClass().getMethod("thermoo$getWetTicks").invoke(player),
              player.getClass().getMethod("thermoo$getColdResistance").invoke(player),
              player.getClass().getMethod("thermoo$getEnvironmentColdResistance").invoke(player));
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  /** The far end of the pool from where the player is. */
  private static double farEnd(ServerPlayer player) {
    return player.getX() > X + 20 ? X + 7 : X + 33;
  }

  private double cartX() {
    return server.computeOnServer(
        s -> {
          for (Entity entity : s.overworld().getAllEntities()) {
            if (EntityType.getKey(entity.getType()).toString().equals("usefulcarts:hand_cart")) {
              return entity.getX();
            }
          }
          throw new AssertionError("there is no hand cart");
        });
  }

  /** Fights a Meadows raid at the homestead's door from the horn to the spoils. */
  private void raid() {
    double x = Homestead.WEST - 3;
    double z = Homestead.RIDGE + 0.5;
    int y = Homestead.FLOOR + 1;
    captures.dress();
    captures.run(
        "item replace entity @a weapon.offhand with shield",
        "item replace entity @a hotbar.0 with iron_sword",
        "item replace entity @a hotbar.1 with cooked_beef 8",
        "item replace entity @a hotbar.2 with bread 8",
        "item replace entity @a hotbar.3 with baked_potato 8",
        "item replace entity @a hotbar.4 with mineheim_mead:healing_mead 3",
        "time set 12550",
        Captures.look(x, y, z, x - 8, y + 1.2, z));
    context.waitTicks(100);
    for (int slot = 1; slot <= 3; slot++) {
      captures.select(slot);
      input.holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
      context.waitTicks(10);
    }
    captures.select(0);
    int deaths = player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)));
    captures.run("execute at @p run mineheim raid start meadows");
    that(raids() == 1, "no raid started");
    int most = 0;
    int waves = 0;
    float lowest = Float.MAX_VALUE;
    int tick = 0;
    boolean shield = false;
    int meads = 3;
    float last = health();
    for (; tick < RAID_TICKS && raids() > 0; tick++) {
      waves = Math.max(waves, wave());
      Raider raider = nearest();
      most = Math.max(most, raider == null ? 0 : raider.count);
      float health = health();
      lowest = Math.min(lowest, health);
      if (health < last) {
        System.out.println(
            "PLAYTEST hit in wave %d at %d s: %.1f by %s, %.1f left, foes %s"
                .formatted(waves, tick / 20, last - health, hurtBy(), health, foes()));
      }
      last = health;
      if (health < 10 && meads > 0) {
        meads--;
        shield = false;
        input.releaseKey(options -> options.keyUse);
        hold(Key.FORWARD, false);
        captures.select(4);
        input.holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 40);
        captures.select(0);
      }
      if (raider == null) {
        input.releaseKey(Key.FORWARD.code);
      } else {
        double distance = raider.me.distanceTo(raider.at);
        face(raider.at);
        // The shield stays up while an archer is far and comes down to strike.
        boolean up = distance > 3.5 && distance < 14;
        if (up != shield) {
          shield = up;
          if (up) {
            input.holdKey(options -> options.keyUse);
          } else {
            input.releaseKey(options -> options.keyUse);
          }
        }
        float ready = context.computeOnClient(mc -> mc.player.getAttackStrengthScale(0));
        hold(Key.FORWARD, distance > 2.5);
        // Between two swings it steps out of reach.
        hold(Key.BACK, distance < 2.5 && ready < 0.7f);
        // It swims up from water and climbs what stands in its way.
        hold(
            Key.JUMP,
            context.computeOnClient(
                mc -> mc.player.isInWater() || mc.player.horizontalCollision));
        if (!shield
            && context.computeOnClient(
                mc ->
                    mc.hitResult instanceof EntityHitResult hit
                        && hit.getEntity() instanceof LivingEntity
                        && mc.player.getAttackStrengthScale(0) >= 0.95f)) {
          input.pressKey(options -> options.keyAttack);
        }
      }
      context.waitTick();
    }
    input.releaseKey(options -> options.keyUse);
    input.releaseKey(Key.FORWARD.code);
    context.waitTicks(20);
    int died =
        player(player -> player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS))) - deaths;
    int spoils = count("minecraft:raw_copper");
    System.out.println(
        "PLAYTEST raid: %d waves in %d s, at most %d raiders at once, health low %.1f, died %d times, %d raw copper won"
            .formatted(waves, tick / 20, most, lowest, died, spoils));
    that(tick < RAID_TICKS, "it was not over after " + RAID_TICKS / 20 + " s, in wave " + waves);
    that(died == 0, "the player died in wave " + waves);
    that(waves == 3, "it ended after wave " + waves);
    that(spoils >= 6, "there were no spoils");
  }

  private void hold(Key key, boolean down) {
    if (down) {
      input.holdKey(key.code);
    } else {
      input.releaseKey(key.code);
    }
  }

  private String hurtBy() {
    return player(
        player -> {
          var source = player.getLastDamageSource();
          if (source == null) {
            return "nothing";
          }
          return source.getMsgId()
              + (source.getEntity() == null
                  ? ""
                  : " " + EntityType.getKey(source.getEntity().getType()).getPath());
        });
  }

  /** What is near and hostile, with its health and distance. */
  private String foes() {
    return player(
        player ->
            String.join(
                ", ",
                player.level()
                    .getEntitiesOfClass(
                        Mob.class,
                        AABB.ofSize(player.position(), 40, 30, 40),
                        mob -> mob instanceof Enemy && mob.isAlive())
                    .stream()
                    .map(
                        mob ->
                            "%s %.0f at %.0f"
                                .formatted(
                                    EntityType.getKey(mob.getType()).getPath(),
                                    mob.getHealth(),
                                    mob.distanceTo(player)))
                    .toList()));
  }

  record Raider(Vec3 me, Vec3 at, int count) {}

  private Raider nearest() {
    return server.computeOnServer(
        s -> nearestHostile(s.getPlayerList().getPlayers().getFirst(), 50));
  }

  static Raider nearestHostile(ServerPlayer player, double range) {
    List<Mob> raiders =
        player
            .level()
            .getEntitiesOfClass(
                Mob.class,
                AABB.ofSize(player.position(), range * 2, 60, range * 2),
                mob -> mob instanceof Enemy && mob.isAlive());
    return raiders.stream()
        .min(Comparator.comparingDouble(mob -> mob.distanceToSqr(player)))
        .map(
            mob ->
                new Raider(
                    player.position(),
                    mob.position().add(0, mob.getBbHeight() * 0.6, 0),
                    raiders.size()))
        .orElse(null);
  }

  private int raids() {
    return server.computeOnServer(s -> active(s).size());
  }

  private int wave() {
    return server.computeOnServer(
        s -> {
          List<?> active = active(s);
          return active.isEmpty() ? 0 : number(active.getFirst(), "wave");
        });
  }

  static List<?> active(MinecraftServer server) {
    try {
      Class<?> raids = Class.forName("dev.cjber.mineheimwilds.raid.Raids");
      Method get = raids.getDeclaredMethod("get", MinecraftServer.class);
      Method active = raids.getDeclaredMethod("active");
      get.setAccessible(true);
      active.setAccessible(true);
      return (List<?>) active.invoke(get.invoke(null, server));
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private void face(Vec3 at) {
    face(context, at);
  }

  static void face(ClientGameTestContext context, Vec3 at) {
    context.runOnClient(
        mc -> {
          Vec3 way = at.subtract(mc.player.getEyePosition());
          mc.player.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
          mc.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
  }

  @SuppressWarnings("unchecked")
  static AttachmentType<Object> powerType() {
    try {
      return (AttachmentType<Object>)
          Class.forName("dev.cjber.mineheimwilds.journey.Powers").getField("POWER").get(null);
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private Optional<Object> power() {
    return player(player -> Optional.ofNullable(player.getAttached(powerType())));
  }

  private boolean active() {
    long now = server.computeOnServer(s -> s.overworld().getGameTime());
    return power()
        .map(
            power -> {
              try {
                return (boolean) power.getClass().getMethod("active", long.class).invoke(power, now);
              } catch (ReflectiveOperationException changed) {
                throw new IllegalStateException(changed);
              }
            })
        .orElse(false);
  }

  /** A power rests for a while after use, which would hold up the next one. */
  private void forgetPower() {
    player(
        player -> {
          Object held = player.removeAttached(powerType());
          try {
            // Nothing else takes back what a power added once it is no longer held.
            Method refresh =
                Class.forName("dev.cjber.mineheimwilds.journey.Powers")
                    .getDeclaredMethod("refresh", ServerPlayer.class);
            refresh.setAccessible(true);
            refresh.invoke(null, player);
          } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
          }
          return held;
        });
  }

  private float attribute(String id) {
    return player(
        player ->
            (float)
                player.getAttributeValue(
                    BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(id)).orElseThrow()));
  }

  private float health() {
    return player(LivingEntity::getHealth);
  }

  private String blockAt(BlockPos pos) {
    return server.computeOnServer(
        s -> BuiltInRegistries.BLOCK.getKey(s.overworld().getBlockState(pos).getBlock()).toString());
  }

  private static String id(ItemStack stack) {
    return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
  }

  private interface OfPlayer<T> {
    T get(ServerPlayer player);
  }

  private <T> T player(OfPlayer<T> of) {
    return server.computeOnServer(s -> of.get(s.getPlayerList().getPlayers().getFirst()));
  }

  /** A number the game or the pack's own mods keep to themselves. */
  private static int number(Object on, String name) {
    for (Class<?> type = on.getClass(); type != null; type = type.getSuperclass()) {
      try {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(on);
      } catch (NoSuchFieldException above) {
        // It belongs to a parent.
      } catch (IllegalAccessException changed) {
        throw new IllegalStateException(changed);
      }
    }
    throw new IllegalStateException("no " + name + " in " + on.getClass());
  }

  private static void that(boolean holds, String otherwise) {
    if (!holds) {
      throw new AssertionError(otherwise);
    }
  }
}
