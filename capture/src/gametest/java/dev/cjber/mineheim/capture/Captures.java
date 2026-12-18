package dev.cjber.mineheim.capture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Plays through a short Mineheim session on a fjord homestead built into a generated world and
 * saves the store and README screenshots, one scene per feature. The scenes with HUD screens and
 * the first-launch look run with the shader off; the scenic ones run with the bundled shader on.
 */
@SuppressWarnings("UnstableApiUsage")
public class Captures implements FabricClientGameTest {
  private static final String SEED = "fjord";
  // Waiting is quicker in a small window; every shot is taken at 1920x1080.
  private static final int FAST_WIDTH = 480;
  private static final int FAST_HEIGHT = 270;
  static final double EYE_HEIGHT = 1.62;
  private static final int HALL_X = Homestead.WEST + 2;
  private static final String SHIELD =
      "shield[base_color=red,banner_patterns=[{pattern:half_vertical,color:black},{pattern:cross,color:white}]]";

  private ClientGameTestContext context;
  private TestServerContext server;

  @Override
  public void runTest(ClientGameTestContext context) {
    this.context = context;
    try (TestSingleplayerContext world =
        context
            .worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(settings -> settings.setSeed(SEED))
            .create()) {
      server = world.getServer();
      context.getInput().resizeWindow(FAST_WIDTH, FAST_HEIGHT);
      run(
          "difficulty normal",
          "gamerule send_command_feedback false",
          "gamerule show_advancement_messages false",
          "gamerule show_death_messages false",
          "gamerule immediate_respawn true",
          "gamerule spawn_monsters false",
          "gamerule advance_weather false",
          "gamerule advance_time false",
          "weather clear",
          "time set 12000",
          "gamemode spectator @a",
          tp(2950, 80, 1815));
      context.runOnClient(
          mc -> {
            mc.options.renderDistance().set(24);
            mc.options.simulationDistance().set(8);
            mc.options.entityDistanceScaling().set(5.0);
            mc.options.bobView().set(false);
            // The server sends only as many chunks as the client last told it to.
            mc.options.broadcastOptions();
          });
      horizon();
      server.runOnServer(s -> new Homestead(s).fellTrees());
      context.waitTicks(20);
      run("gamerule random_tick_speed 2000");
      context.waitTicks(40);
      run("gamerule random_tick_speed 3", "kill @e[type=item]");
      server.runOnServer(s -> new Homestead(s).build());
      run("kill @e[type=item]");
      server.runOnServer(s -> new Homestead(s).raiders());
      run(
          "summon shippy-ships:spruce_cog "
              + (Homestead.JETTY + 6)
              + " 63 "
              + (Homestead.JETTY_END - 4)
              + " {Rotation:[0f,0f],OpenSail:1f,SailColor:0,SailPattern:4,PatternColor:14}");

      // Xaero's World Map deadlocks the Fabric client gametest disconnect (the render thread waits
      // in IntegratedServer.halt while the server thread waits for the next test phase), so the
      // run ends here, failing if a scene threw.
      try {
        String film = System.getenv("CAPTURE_FILM");
        if (film == null || film.isEmpty()) {
          scenes();
        } else {
          new Film(this, context).shoot(film);
        }
      } catch (Throwable failure) {
        failure.printStackTrace();
        Runtime.getRuntime().halt(1);
      }
      Runtime.getRuntime().halt(0);
    }
  }

  private void scenes() {
    // The shader is off at first launch, and for the screens.
    if (scene("screens")) {
      rest();
      screens();
    }
    if (scene("stamina")) {
      stamina();
    }
    if (scene("portal")) {
      portal();
    }

    shaders(true);
    if (scene("homestead")) {
      view("1-homestead", 12200, 2913, 75, 1825, 2961, 77, 1813);
      view("6-ship", 12200, 2937, 65.5, 1843, 2963, 72, 1816);
      header();
    }
    if (scene("island")) {
      island();
    }
    if (scene("ore")) {
      ore();
    }
    if (scene("hearth")) {
      hearth();
    }
    if (scene("mead")) {
      mead();
    }
    if (scene("grave")) {
      grave();
    }
    if (scene("map")) {
      map();
    }
    // Last, as it turns the homestead's bank snowy.
    if (scene("cold")) {
      cold();
    }
  }

  /** Whether a scene runs: all of them, or only the one named by CAPTURE_ONLY while iterating. */
  private static boolean scene(String name) {
    String only = System.getenv("CAPTURE_ONLY");
    return only == null || only.isEmpty() || only.equals(name);
  }

  /** A wide view of the homestead without the HUD. */
  private void view(
      String name, int time, double x, double y, double z, double atX, double atY, double atZ) {
    run("gamemode spectator @a", "time set " + time, look(x, y, z, atX, atY, atZ));
    context.runOnClient(mc -> mc.options.fov().set(50));
    drawn();
    shot(name, false);
  }

  /**
   * The store header's frame, 1920x640: from the fjord into the sunset, the cog at the jetty and the
   * longhouse up the bank on the right, open sky on the left for the title scripts/header.py sets.
   */
  private void header() {
    run("gamemode spectator @a", "time set 12200", look(2977, 65, 1857, 2946, 75.4, 1812.5));
    context.runOnClient(mc -> mc.options.fov().set(31));
    drawn();
    frame("header", false, 1920, 640, -1, -1);
  }

  /** Three foods eaten beside the hearth, then a rest until Rested. */
  private void rest() {
    run(
        "gamemode survival @a",
        "clear @a",
        "give @a cooked_salmon 8",
        "give @a bread 8",
        "give @a baked_potato 8",
        // Under the tie beam nearest the fire.
        look(
            Homestead.HEARTH - 3.5,
            Homestead.FLOOR + 1,
            Homestead.RIDGE + 0.5,
            Homestead.HEARTH + 0.5,
            Homestead.FLOOR + 1.7,
            Homestead.RIDGE + 0.5));
    settle(40);
    for (int slot = 2; slot >= 0; slot--) {
      select(slot);
      context.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
      context.waitTicks(10);
    }
    // The server can run behind the client here, so wait on the effect rather than a fixed time.
    for (int round = 0; round < 60 && !rested(); round++) {
      context.waitTicks(20);
    }
    if (!rested()) {
      throw new AssertionError("the player did not become Rested by the hearth");
    }
  }

  private boolean rested() {
    return server.computeOnServer(
        s ->
            s.getPlayerList().getPlayers().getFirst().getActiveEffects().stream()
                .anyMatch(effect -> effect.getDescriptionId().endsWith(".rested")));
  }

  /**
   * The raider's kit: a fur hood, fur-lined mail and a painted shield. Seen from behind, a metal helm
   * draws as a plain block and bare dark hair as a black one, where the hood keeps its fur.
   */
  void dress() {
    run(
        "item replace entity @a armor.head with frostiful:fur_helmet",
        "item replace entity @a armor.chest with frostiful:fur_padded_chainmail_chestplate",
        "item replace entity @a armor.legs with frostiful:fur_padded_chainmail_leggings",
        "item replace entity @a armor.feet with frostiful:fur_padded_chainmail_boots",
        "item replace entity @a weapon.offhand with " + SHIELD);
  }

  /** The inventory with its effects, then the skills screen. */
  private void screens() {
    dress();
    run(
        "give @a iron_axe",
        "give @a iron_sword",
        "give @a iron_pickaxe",
        "give @a bow",
        "give @a arrow 48",
        "give @a torch 32",
        "give @a spruce_log 40",
        "give @a raw_iron 23",
        "give @a raw_copper 31",
        "give @a leather 9",
        "give @a farmersdelight:cooking_pot",
        "give @a wheat_seeds 14");
    context.waitTicks(10);
    LocalPlayer player = context.computeOnClient(mc -> mc.player);
    context.setScreen(() -> new InventoryScreen(player));
    shot("3-inventory", true, 1919, 420);
    context.setScreen(() -> null);

    String[][] levels = {
      {"walking_speed", "18"}, {"strength", "14"}, {"vitality", "9"}, {"jump", "12"},
      {"oxygen", "4"}, {"swim_speed", "7"}, {"fishing_speed", "5"}, {"fishing_luck", "3"},
      {"toughness", "8"}, {"pickaxe_breaking_speed", "16"}, {"axe_breaking_speed", "11"},
      {"shovel_breaking_speed", "10"}, {"archery", "6"}, {"farming", "9"}, {"cooking", "7"},
    };
    for (String[] level : levels) {
      run(
          "experienceskills set @a " + level[0] + " " + level[1] + " levels",
          "experienceskills add @a " + level[0] + " " + level[1] + " points");
    }
    context.waitTicks(10);
    context.getInput().pressKey(GLFW.GLFW_KEY_R);
    context.waitTicks(5);
    shot("7-skills", true, 1919, 1079);
    context.setScreen(() -> null);
  }

  /** A fight at the longhouse door at dusk, seen from behind, the stamina bar half spent. */
  private void stamina() {
    int ground = top(2932, 1802);
    double ahead = Math.atan2(Homestead.RIDGE + 0.5 - 1802.5, Homestead.WEST + 0.5 - 2932.5);
    // Cut the bank on the left down to a gentle slope and clear the stone beside the player, so the
    // ground between the camera and the house is open.
    for (int bx = 2925; bx <= 2937; bx++) {
      for (int bz = 1793; bz <= 1811; bz++) {
        double dx = bx + 0.5 - 2932.5;
        double dz = bz + 0.5 - 1802.5;
        double forward = dx * Math.cos(ahead) + dz * Math.sin(ahead);
        double left = dx * Math.sin(ahead) - dz * Math.cos(ahead);
        // On the right the raised edge of the path runs on toward the door.
        boolean right = left < -1;
        if (forward < -5 || forward > (right ? 5 : 3) || left < -3 || left > 7) {
          continue;
        }
        // Level with the player on the right, rising gently with distance on the bank side.
        int keep = right ? ground : ground + Math.max(0, (int) Math.ceil(forward) - 1);
        run(
            f(bx, keep + 1, bz, bx, ground + 8, bz, "air"),
            f(bx, keep, bz, bx, keep, bz, "grass_block replace dirt"));
      }
    }
    // The cut takes the homestead's torch post on the bank with it, so it goes back on the new ground.
    int post = top(2932, 1799);
    run(
        f(2932, post + 1, 1799, 2932, post + 2, 1799, "spruce_fence"),
        s(2932, post + 3, 1799, "torch"));
    // The enemy closes in from the left, nearer the camera than the player, so the two stand apart
    // in the frame.
    double side = ahead - Math.toRadians(60);
    double foeX = 2932.5 + 2 * Math.cos(side);
    double foeZ = 1802.5 + 2 * Math.sin(side);
    int foe = top((int) Math.floor(foeX), (int) Math.floor(foeZ));
    float foeYaw = (float) Math.toDegrees(Math.atan2(-(2932.5 - foeX), 1802.5 - foeZ));
    run(
        "time set 12900",
        // Nothing in the off hand, so the shield does not cover the enemy.
        "item replace entity @a weapon.offhand with air",
        "item replace entity @a hotbar.0 with iron_axe",
        // Bushes and tall grass on the bank would fill the corner of the frame behind the player.
        f(2926, ground - 2, 1796, 2934, ground + 6, 1807, "air replace #minecraft:leaves"),
        f(2926, ground - 2, 1796, 2934, ground + 6, 1807, "air replace #minecraft:replaceable"),
        "attribute @p camera_distance base set 3.5",
        // Toward the door, with the enemy off to the left of the player rather than behind them.
        look(
            2932.5,
            ground + 1,
            1802.5,
            Homestead.WEST + 0.5,
            Homestead.FLOOR + 2,
            Homestead.RIDGE + 0.5));
    select(0);
    // Seen from behind, the game draws no crosshair.
    camera(CameraType.THIRD_PERSON_BACK);
    settle(40);
    // Jump until about half the bar is spent.
    for (int round = 0; round < 60 && staminaLeft() > 0.45f; round++) {
      context.getInput().holdKeyFor(options -> options.keyJump, 10);
    }
    run(
        "summon zombie "
            + foeX
            + " "
            + (foe + 1)
            + " "
            + foeZ
            + " {NoAI:1b,Rotation:["
            + foeYaw
            + "f,0f],"
            + "equipment:{mainhand:{id:\"minecraft:iron_axe\"}}}");
    context.waitTicks(16);
    run("swing @e[type=zombie] mainhand");
    shot("4-stamina", true);
    run(
        "kill @e[type=zombie]",
        "item replace entity @a weapon.offhand with " + SHIELD,
        "attribute @p camera_distance base reset");
    camera(CameraType.FIRST_PERSON);
  }

  /** An island coast seen from the deck of a cog standing offshore. */
  private void island() {
    int shipX = Homestead.JETTY - 20;
    int shipZ = Homestead.JETTY_END + 45;
    run(
        "summon shippy-ships:spruce_cog "
            + shipX
            + " 63 "
            + shipZ
            + " {Rotation:[180f,0f],OpenSail:1f,SailColor:0,SailPattern:4,PatternColor:14}",
        "gamemode spectator @a",
        "time set 12300",
        look(
            shipX - 2.5,
            68,
            shipZ - 8,
            Homestead.JETTY - 5,
            Homestead.FLOOR + 4,
            Homestead.JETTY_END - 22));
    context.runOnClient(mc -> mc.options.fov().set(58));
    drawn();
    shot("12-island-coast", false);
  }

  /** Copper ore exposed in a taiga outcrop, the Black Forest tier's metal. */
  private void ore() {
    BlockPos site =
        server.computeOnServer(
            s -> clearing(s.overworld(), Homestead.WEST - 40, Homestead.RIDGE - 55, 4, false));
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    run(
        f(x - 4, y + 1, z - 3, x + 4, y + 7, z + 10, "air replace #minecraft:leaves"),
        f(x - 4, y + 1, z - 3, x + 4, y + 7, z + 10, "air replace #minecraft:replaceable"),
        // A low mossy boulder with a copper vein showing on its south face.
        f(x - 3, y, z - 3, x + 3, y + 2, z - 1, "stone"),
        f(x - 2, y, z - 1, x + 2, y + 3, z, "stone"),
        f(x - 1, y, z + 1, x + 1, y + 1, z + 1, "mossy_cobblestone"),
        s(x - 2, y + 1, z, "mossy_cobblestone"),
        s(x - 2, y + 2, z, "mossy_cobblestone"),
        s(x + 2, y + 1, z, "mossy_cobblestone"),
        s(x + 2, y + 2, z, "mossy_cobblestone"),
        s(x, y, z, "copper_ore"),
        s(x - 1, y + 1, z, "copper_ore"),
        s(x, y + 1, z, "copper_ore"),
        s(x + 1, y + 1, z, "copper_ore"),
        s(x, y + 2, z, "copper_ore"),
        s(x + 1, y + 2, z, "copper_ore"),
        s(x, y + 3, z, "copper_ore"),
        s(x + 2, y + 2, z - 1, "copper_ore"),
        s(x - 1, y, z + 1, "copper_ore"),
        "gamemode survival @a",
        "clear @a",
        "weather clear",
        "time set 12500",
        "item replace entity @a armor.head with copper_helmet",
        "item replace entity @a armor.chest with copper_chestplate",
        "item replace entity @a armor.legs with copper_leggings",
        "item replace entity @a armor.feet with copper_boots",
        "item replace entity @a weapon.offhand with air",
        "item replace entity @a hotbar.0 with copper_pickaxe",
        "item replace entity @a hotbar.1 with raw_copper 23",
        "item replace entity @a hotbar.2 with copper_ingot 12",
        "attribute @p camera_distance base set 4",
        look(x + 0.5, y + 1, z + 5.5, x + 0.5, y + 2, z));
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    context.runOnClient(mc -> mc.options.fov().set(65));
    settle(40);
    run("swing @a mainhand");
    shot("13-copper-ore", false);
    run("attribute @p camera_distance base reset");
    camera(CameraType.FIRST_PERSON);
  }

  /** The share of the stamina bar left, read from Stamina Attributes on the client's player. */
  private float staminaLeft() {
    return context.computeOnClient(
        mc -> {
          try {
            Object player = mc.player;
            float stamina =
                (float) player.getClass().getMethod("staminaattributes$getStamina").invoke(player);
            float max =
                (float) player.getClass().getMethod("staminaattributes$getMaxStamina").invoke(player);
            return stamina / max;
          } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
          }
        });
  }

  /** Stepping into a portal in a ring of standing stones with iron, and being turned back. */
  private void portal() {
    BlockPos site = ring();
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    run(
        "time set 12300",
        "item replace entity @a hotbar.0 with iron_ingot 12",
        "item replace entity @a hotbar.1 with raw_copper 20",
        "attribute @p camera_distance base set 4",
        // Beside the portal rather than in front of it, so the lit frame shows next to the player.
        look(x - 1.5, y + 2, z + 3, x + 6, y + 3, z + 2.2));
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    settle(80);
    run("execute as @a at @s run tp @s " + (x + 0.5) + " " + (y + 2) + " " + (z + 0.5) + " ~ ~");
    context.waitTicks(5);
    run(
        "execute as @a at @s run tp @s " + (x - 1.5) + " " + (y + 2) + " " + (z + 3) + " ~ ~");
    context.waitTicks(20);
    shot("5-portal", true);
    run("attribute @p camera_distance base reset");
    camera(CameraType.FIRST_PERSON);
  }

  /**
   * A lit portal in a ring of standing stones, in the woods north of the homestead and out of sight
   * of the wide views. Returns the ground under the portal.
   */
  BlockPos ring() {
    BlockPos site = server.computeOnServer(s -> clearing(s.overworld(), 2933, 1695, 7, false));
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    // Fell the trees inside the ring, then raise standing stones around the portal, open on the
    // side the camera looks from.
    run(
        f(x - 9, y + 1, z - 9, x + 9, y + 40, z + 9, "air replace #minecraft:logs"),
        f(x - 9, y + 1, z - 9, x + 9, y + 40, z + 9, "air replace #minecraft:leaves"),
        "kill @e[type=item]");
    // Frostiful's glowing sun lichen on the rocks around the clearing reads as lava beside the
    // portal.
    run(f(x - 14, y - 2, z - 14, x + 14, y + 8, z + 14, "air replace #frostiful:sun_lichens"));
    buildPortal(site);
    for (int stone = 0; stone < 10; stone++) {
      double angle = stone * Math.PI / 5;
      int sx = x + (int) Math.round(Math.cos(angle) * 6);
      int sz = z + (int) Math.round(Math.sin(angle) * 6);
      if (sx < x && sz > z) {
        continue;
      }
      int sy = top(sx, sz);
      int height = 2 + stone % 2;
      run(
          f(sx, sy + 1, sz, sx, sy + height, sz, "mossy_cobblestone"),
          s(sx, sy + height + 1, sz, "mossy_cobblestone_wall"));
    }
    return site;
  }

  /**
   * The world map after walking the land around the homestead. It is a screen, so it is taken with
   * the shader off and a short view distance, which loads each stop of the walk quickly.
   */
  private void map() {
    shaders(false);
    context.runOnClient(
        mc -> {
          mc.options.renderDistance().set(8);
          mc.options.broadcastOptions();
        });
    run("gamemode spectator @a", "weather clear");
    for (int dx = -192; dx <= 192; dx += 128) {
      for (int dz = -128; dz <= 128; dz += 128) {
        run(tp(2950 + dx, 130, 1815 + dz));
        context.waitTicks(100);
      }
    }
    run("gamemode survival @a", tp(2933.5, top(2933, 1801) + 1, 1801.5));
    settle(40);
    context.getInput().pressKey(GLFW.GLFW_KEY_M);
    context.waitTicks(40);
    context.getInput().scroll(2);
    context.waitTicks(60);
    // At the right edge between the compass and the buttons, off the land, so no tile is lit.
    shot("10-map", true, 1919, 290);
    context.setScreen(() -> null);
  }

  /** Inside the longhouse at night, looking down the hall to the fire and the crew beside it. */
  private void hearth() {
    run(
        "gamemode survival @a",
        "time set 15000",
        "item replace entity @a hotbar.0 with air",
        look(
            HALL_X + 0.5,
            Homestead.FLOOR + 1,
            Homestead.RIDGE + 0.5,
            Homestead.HEARTH + 0.5,
            Homestead.FLOOR + 1.8,
            Homestead.RIDGE + 0.5));
    select(0);
    // Invisible with an empty hand, the player's arm does not cover the hall. Smoke shows at every
    // particle setting.
    particles(ParticleStatus.MINIMAL);
    run("effect give @a invisibility 60 0 true");
    // Narrow enough to leave the posts beside the camera out of the frame.
    context.runOnClient(mc -> mc.options.fov().set(55));
    drawn();
    shot("2-hearth", false);
    run("effect clear @a invisibility");
    particles(ParticleStatus.ALL);
  }

  /**
   * Four fermenters along the longhouse wall, three ready and one still working: a wide view from the
   * hall, then a drink of healing mead from the bench in front of them.
   */
  private void mead() {
    fermenters();
    int wall = Homestead.RIDGE - 4;
    int floor = Homestead.FLOOR + 1;
    view("11-mead", 15000, Homestead.HEARTH + 3.2, floor + 1.4, wall + 3.6,
        Homestead.HEARTH + 0.5, floor + 0.6, wall + 0.5);
  }

  /** Four fermenters along the longhouse's north wall, three ready and one still working. */
  void fermenters() {
    int wall = Homestead.RIDGE - 4;
    int floor = Homestead.FLOOR + 1;
    String[] batches = {
      "kind=healing,ready=true",
      "kind=swiftness,ready=true",
      "kind=warding,ready=true",
      "kind=healing,ready=false"
    };
    for (int i = 0; i < batches.length; i++) {
      run(s(Homestead.HEARTH - 3 + 2 * i, floor, wall, "mineheim_mead:mead_fermenter[" + batches[i] + "]"));
    }
  }

  /** The grave a death leaves under the spruce, with everything the player carried. */
  private void grave() {
    // Under the spruce north of the homestead.
    BlockPos site = server.computeOnServer(s -> clearing(s.overworld(), 2955, 1745, 3, true));
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    run(
        "time set 13000",
        "gamemode survival @a",
        // Plants and low branches around the grave would show through its label.
        f(x - 3, y + 1, z - 2, x + 3, y + 4, z + 4, "air replace #minecraft:replaceable"),
        f(x - 3, y + 1, z - 2, x + 3, y + 4, z + 4, "air replace #minecraft:leaves"),
        f(x - 3, y + 1, z - 2, x + 3, y + 4, z + 4, "air replace #minecraft:flowers"),
        "give @a bread 12",
        // The only light under the trees.
        s(x + 1, y + 1, z, "soul_lantern"),
        "spawnpoint @a " + x + " " + (y + 1) + " " + (z + 6),
        tp(x + 0.5, y + 1, z + 0.5));
    settle(20);
    run("kill @a");
    context.waitTicks(60);
    run("gamemode spectator @a", look(x + 0.5, y + 1.4, z + 2.6, x + 0.5, y + 1.6, z + 0.5));
    // A grave lands at a random angle: turn its face to the camera, to the south.
    face(new BlockPos(x, y + 1, z), 8);
    context.runOnClient(mc -> mc.options.fov().set(55));
    drawn();
    shot("9-grave", true);
  }

  /** Freezing in a snowstorm on the way back to the longhouse door, seen from behind. */
  private void cold() {
    int west = Homestead.WEST;
    int ridge = Homestead.RIDGE;
    // The homestead's bank is rainy taiga. Snowy ground and a snowy biome on the path to the door
    // make the storm snow here, for the last shot only.
    for (int z = ridge - 16; z < ridge + 16; z += 8) {
      // In strips, under the command's block limit.
      run(
          "fillbiome " + (west - 34) + " 60 " + z + " " + (west + 4) + " 100 " + (z + 7)
              + " minecraft:snowy_taiga");
    }
    server.runOnServer(s -> snow(s.overworld(), west - 30, ridge - 12, west - 3, ridge + 12));
    int ground = top(west - 17, ridge + 2);
    run(
        f(
            west - 24,
            ground - 3,
            ridge - 5,
            west - 6,
            ground + 8,
            ridge + 5,
            "air replace #minecraft:leaves"),
        "gamemode survival @a",
        "clear @a",
        "weather rain",
        "time set 12500",
        "item replace entity @a hotbar.0 with iron_axe",
        "item replace entity @a hotbar.1 with bread 7",
        "item replace entity @a hotbar.2 with baked_potato 7",
        "item replace entity @a hotbar.3 with cooked_salmon 7",
        "item replace entity @a hotbar.4 with iron_pickaxe",
        "item replace entity @a hotbar.5 with bow",
        "item replace entity @a hotbar.6 with arrow 48",
        "item replace entity @a hotbar.7 with torch 32",
        "attribute @p camera_distance base set 4",
        // Aimed past the door's south side, so the lit door shows beside the player.
        look(west - 16.5, ground + 1, ridge + 2.5, west + 0.5, Homestead.FLOOR + 2, ridge + 5.5));
    dress();
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    shaders(true);
    context.runOnClient(
        mc -> {
          mc.options.fov().set(70);
          // Up the bank's steps without stopping.
          mc.options.autoJump().set(true);
        });
    drawn();
    run("thermoo temperature set @a -6000");
    // Frostiful's advancement toast covers the effect icons for a few seconds.
    settle(140);
    run("thermoo temperature set @a -6000");
    // Walking only while the shot settles, so the player is still well short of the door.
    context.getInput().holdKey(options -> options.keyUp);
    shot("8-cold", true);
    context.getInput().releaseKey(options -> options.keyUp);
  }

  /** Two layers of snow on the open ground of an area. */
  private static void snow(ServerLevel level, int x1, int z1, int x2, int z2) {
    BlockState layer = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2);
    for (int x = x1; x <= x2; x++) {
      for (int z = z1; z <= z2; z++) {
        BlockPos at = new BlockPos(x, ground(level, x, z), z);
        if (level.getBlockState(at).isFaceSturdy(level, at, Direction.UP)
            && level.getFluidState(at.above()).isEmpty()
            && level.getBlockState(at.above()).canBeReplaced()) {
          level.setBlockAndUpdate(at.above(), layer);
        }
      }
    }
  }

  /**
   * The flattest dry ground in the taiga near a point, judged over a radius around it. A shaded
   * spot also has a tree's crown over it and no trunk inside the radius.
   */
  private static BlockPos clearing(ServerLevel level, int cx, int cz, int radius, boolean shaded) {
    BlockPos best = null;
    int bestSpread = Integer.MAX_VALUE;
    for (int x = cx - 32; x <= cx + 32; x += 2) {
      for (int z = cz - 32; z <= cz + 32; z += 2) {
        int y = floor(level, x, z);
        BlockPos at = new BlockPos(x, y, z);
        if (!level.getBiome(at).is(BiomeTags.IS_TAIGA)
            || (shaded && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 < y + 6)) {
          continue;
        }
        int low = y;
        int high = y;
        boolean fits = true;
        for (int dx = -radius; dx <= radius && fits; dx++) {
          for (int dz = -radius; dz <= radius && fits; dz++) {
            if (dx * dx + dz * dz > radius * radius) {
              continue;
            }
            int h = floor(level, x + dx, z + dz);
            BlockPos ground = new BlockPos(x + dx, h, z + dz);
            low = Math.min(low, h);
            high = Math.max(high, h);
            fits =
                level.getFluidState(ground).isEmpty()
                    && level.getFluidState(ground.above()).isEmpty()
                    && !(shaded && level.getBlockState(ground.above()).is(BlockTags.LOGS));
          }
        }
        if (fits && high - low < bestSpread) {
          best = at;
          bestSpread = high - low;
        }
      }
    }
    if (best == null) {
      throw new AssertionError("no dry taiga ground near " + cx + " " + cz + " for seed " + SEED);
    }
    return best;
  }

  /** The ground under any tree trunk standing on it. */
  private static int floor(ServerLevel level, int x, int z) {
    int y = ground(level, x, z);
    while (level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.LOGS)) {
      y--;
    }
    return y;
  }

  private void shot(String name, boolean hud) {
    shot(name, hud, -1, -1);
  }

  /**
   * Takes a 1920x1080 shot, with or without the HUD. A cursor spot, for an open screen, is one that
   * shows no tooltip or highlight.
   */
  private void shot(String name, boolean hud, double cursorX, double cursorY) {
    frame("mineheim-" + name, hud, 1920, 1080, cursorX, cursorY);
  }

  private void frame(
      String file, boolean hud, int width, int height, double cursorX, double cursorY) {
    context.runOnClient(
        mc -> {
          mc.options.hideGui = !hud;
          mc.getToastManager().clear();
          mc.gui.getChat().clearMessages(false);
        });
    context.getInput().resizeWindow(width, height);
    if (cursorX >= 0) {
      context.getInput().setCursorPos(cursorX, cursorY);
    }
    // Enough frames for the shader's antialiasing and exposure to settle.
    context.waitTicks(16);
    save(file);
    context.getInput().resizeWindow(FAST_WIDTH, FAST_HEIGHT);
    context.runOnClient(mc -> mc.options.hideGui = false);
  }

  /** Waits until the view is meshed, which starts over each time the shader is switched. */
  void drawn() {
    context.waitTicks(40);
    for (int round = 0; round < 60; round++) {
      if (context.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) {
        break;
      }
      context.waitTicks(60);
    }
  }

  /** Waits for the land to the horizon to be generated and drawn. */
  private void horizon() {
    context.waitTicks(100);
    int[] last = {-1};
    for (int round = 0; round < 60; round++) {
      int loaded = context.computeOnClient(mc -> mc.level.getChunkSource().getLoadedChunksCount());
      if (loaded == last[0] && loaded > 1500) {
        break;
      }
      last[0] = loaded;
      System.out.println("horizon " + round + " chunks " + loaded);
      context.waitTicks(200);
    }
    context.waitTicks(100);
  }

  void shaders(boolean on) {
    context.runOnClient(mc -> IrisApi.getInstance().getConfig().setShadersEnabledAndApply(on));
  }

  /**
   * Saves the last frame the game drew. Fabric's own screenshot renders a frame outside the game's
   * loop, which Sodium and Iris do not support.
   */
  private void save(String name) {
    Path file =
        FabricLoader.getInstance().getGameDir().resolve("screenshots/" + name + ".png");
    AtomicBoolean saved = new AtomicBoolean();
    context.runOnClient(
        mc ->
            Screenshot.takeScreenshot(
                mc.getMainRenderTarget(),
                image -> {
                  try (image) {
                    Files.createDirectories(file.getParent());
                    image.writeToFile(file);
                    saved.set(true);
                  } catch (IOException e) {
                    throw new UncheckedIOException(e);
                  }
                }));
    context.waitFor(mc -> saved.get());
    System.out.println("saved " + name + " at " + System.currentTimeMillis() / 1000);
  }

  /** Turns a grave, which lands at a random angle. */
  private void face(BlockPos grave, int turn) {
    server.runOnServer(
        s -> {
          ServerLevel level = s.overworld();
          level.setBlockAndUpdate(
              grave,
              level.getBlockState(grave).setValue(BlockStateProperties.ROTATION_16, turn));
        });
  }

  void run(String... commands) {
    for (String command : commands) {
      server.runCommand(command);
    }
  }

  private void select(int slot) {
    context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
  }

  private void particles(ParticleStatus status) {
    context.runOnClient(mc -> mc.options.particles().set(status));
  }

  private void camera(CameraType type) {
    context.runOnClient(mc -> mc.options.setCameraType(type));
  }

  /** Stands at a spot with the eyes on a point: the command itself aims from the feet. */
  static String look(double x, double y, double z, double atX, double atY, double atZ) {
    return tp(x, y, z) + " facing " + atX + " " + (atY - EYE_HEIGHT) + " " + atZ;
  }

  private static String tp(double x, double y, double z) {
    return "tp @a " + x + " " + y + " " + z;
  }

  private void settle(int ticks) {
    drawn();
    context.waitTicks(ticks);
  }

  /** The ground block of a column: grass, not a log, leaf or plant. */
  int top(int x, int z) {
    return server.computeOnServer(s -> ground(s.overworld(), x, z));
  }

  private static int ground(ServerLevel level, int x, int z) {
    level.getChunk(x >> 4, z >> 4);
    return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
  }

  /** A lit portal on a low mossy dais, facing west, with a chest beside it for the metal. */
  private void buildPortal(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        f(x - 3, y + 1, z - 3, x + 2, y + 8, z + 4, "air"),
        f(x - 3, y - 3, z - 3, x + 2, y, z + 4, "cobblestone"),
        f(x - 3, y + 1, z - 3, x + 2, y + 1, z + 4, "stone_bricks"),
        s(x - 3, y + 1, z - 2, "mossy_stone_bricks"),
        s(x - 2, y + 1, z + 1, "mossy_stone_bricks"),
        s(x - 1, y + 1, z - 1, "cracked_stone_bricks"),
        s(x - 3, y + 1, z + 3, "mossy_stone_bricks"),
        f(x - 4, y + 1, z - 1, x - 4, y + 1, z + 2, "stone_brick_stairs[facing=east]"),
        f(x, y + 1, z - 1, x, y + 5, z + 2, "obsidian"),
        f(x, y + 2, z, x, y + 4, z + 1, "nether_portal[axis=z]"),
        f(x, y + 2, z - 3, x, y + 3, z - 3, "mossy_stone_brick_wall"),
        s(x, y + 4, z - 3, "lantern"),
        f(x, y + 2, z + 4, x, y + 3, z + 4, "mossy_stone_brick_wall"),
        s(x, y + 4, z + 4, "lantern"),
        s(x - 1, y + 2, z + 4, "chest[facing=west]"),
        s(x - 1, y + 2, z - 3, "barrel[facing=up]"));
  }

  private static String f(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
    return "fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + block;
  }

  private static String s(int x, int y, int z, String block) {
    return "setblock " + x + " " + y + " " + z + " " + block;
  }
}
