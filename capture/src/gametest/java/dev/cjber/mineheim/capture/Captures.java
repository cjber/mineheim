package dev.cjber.mineheim.capture;

import com.mojang.datafixers.util.Pair;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Plays through a short Mineheim session in a generated world and saves the store and README
 * screenshots, one scene per feature. Every scene stands on natural terrain picked from the seed.
 */
@SuppressWarnings("UnstableApiUsage")
public class Captures implements FabricClientGameTest {
  private static final String SEED = "fjord";
  // Waiting is quicker in a small window; every shot is taken at 1920x1080.
  private static final int FAST_WIDTH = 480;
  private static final int FAST_HEIGHT = 270;
  private static final double EYE_HEIGHT = 1.62;
  private static final Predicate<Holder<Biome>> HOME = biome -> biome.is(Biomes.MEADOW);
  private static final Predicate<Holder<Biome>> SNOWY =
      biome -> biome.is(Biomes.SNOWY_TAIGA) || biome.is(Biomes.SNOWY_PLAINS);

  private ClientGameTestContext context;
  private TestSingleplayerContext world;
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
      this.world = world;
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
          tp(4855, 80, -9580));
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
      homestead();

      // Xaero's World Map deadlocks the Fabric client gametest disconnect (the render thread waits
      // in IntegratedServer.halt while the server thread waits for the next test phase), so the
      // run ends here once every screenshot is saved.
      Runtime.getRuntime().halt(0);
    }
  }

  /** The homestead from the water, from the hill to its west and from the shore below it. */
  private void homestead() {
    double[][] views = {
      {4812, 68, -9549, 4858, 75, -9577, 45},
      {4818, 75, -9570, 4866, 77, -9582, 50},
      {4842, 65.5, -9552, 4868, 72, -9579, 50},
    };
    String[] names = {"water", "hill", "shore"};
    int[] times = {11700, 12200, 12550};
    shaders(true);
    for (int time : times) {
      for (int i = 0; i < views.length; i++) {
        double[] v = views[i];
        run("time set " + time, look(v[0], v[1], v[2], v[3], v[4], v[5]));
        context.runOnClient(mc -> mc.options.fov().set((int) v[6]));
        drawn();
        scenic("hero-" + names[i] + "-" + time);
      }
    }
    shaders(false);
  }

  /** Waits until the view is meshed, which starts over each time the shader is switched. */
  private void drawn() {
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

  /** A wide shot without the HUD. */
  private void scenic(String name) {
    context.runOnClient(mc -> mc.options.hideGui = true);
    context.getInput().resizeWindow(1920, 1080);
    // Enough frames for the shader's antialiasing and exposure to settle.
    context.waitTicks(16);
    save(name);
    context.getInput().resizeWindow(FAST_WIDTH, FAST_HEIGHT);
    context.runOnClient(mc -> mc.options.hideGui = false);
  }

  private void shaders(boolean on) {
    context.runOnClient(mc -> IrisApi.getInstance().getConfig().setShadersEnabledAndApply(on));
  }

  /**
   * Saves the last frame the game drew. Fabric's own screenshot renders a frame outside the game's
   * loop, which Sodium and Iris do not support.
   */
  private void save(String name) {
    Path file =
        FabricLoader.getInstance().getGameDir().resolve("screenshots/mineheim-" + name + ".png");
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

  /** The longhouse from outside at sunrise, lit from within. */
  private void longhouse(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        "time set 23400",
        "gamemode spectator @a",
        look(x - 15, y + 2, z + 8, x - 3, y + 4.2, z));
    settle(80);
    shot(true, "1-longhouse");
    // Indoors the taller smoke of the hay would hide the fire.
    run(s(x, y, z, "cobblestone"));
  }

  /** Three foods eaten by the hearth, then a rest until Rested. */
  private void hearth(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        "gamemode survival @a",
        "clear @a",
        "give @a cooked_salmon 8",
        "give @a bread 8",
        "give @a baked_potato 8",
        look(x - 2.7, y + 1, z + 0.5, x + 0.5, y + 1.7, z + 0.5));
    settle(40);
    for (int slot = 2; slot >= 0; slot--) {
      select(slot);
      context.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
      context.waitTicks(10);
    }
    context.waitTicks(20 * 22);
    // Invisible with an empty hand, the player's arm does not cover the room, and without the
    // swirls of the effects nothing drifts across the camera. Smoke shows at every setting.
    particles(ParticleStatus.MINIMAL);
    select(8);
    run("effect give @a invisibility 60 0 true");
    context.waitTicks(20);
    shot(false, "2-hearth");
    run("effect clear @a invisibility");
  }

  /** The inventory with its effects, then the skills screen, both opened by the hearth. */
  private void screens() {
    run(
        "item replace entity @a armor.head with frostiful:fur_helmet",
        "item replace entity @a armor.chest with frostiful:fur_chestplate",
        "item replace entity @a armor.legs with frostiful:fur_leggings",
        "item replace entity @a armor.feet with frostiful:fur_boots",
        "item replace entity @a weapon.offhand with shield",
        "give @a iron_sword",
        "give @a iron_axe",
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
    parkCursor(1919, 420);
    shot(false, "3-inventory");
    particles(ParticleStatus.ALL);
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
    parkCursor(1919, 1079);
    shot(false, "7-skills");
    context.setScreen(() -> null);
  }

  /** A fight on the path to the longhouse, stamina mostly spent. */
  private void stamina(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    int ground = top(x - 21, z + 1);
    run(
        "time set 11000",
        "item replace entity @a weapon.offhand with air",
        look(x - 20.5, ground + 1, z + 1.5, x - 10, ground + 2.4, z + 1.5));
    select(3);
    settle(40);
    context.getInput().holdKeyFor(options -> options.keyJump, 300);
    run(
        "summon zombie "
            + (x - 16.7)
            + " "
            + (y + 1)
            + " "
            + (z + 1.5)
            + " {NoAI:1b,Rotation:[90f,0f],"
            + "equipment:{head:{id:\"minecraft:chainmail_helmet\"},"
            + "mainhand:{id:\"minecraft:iron_axe\"}}}");
    context.waitTicks(16);
    run("swing @e[type=zombie] mainhand");
    shot(false, "4-stamina");
    run("kill @e[type=zombie]", "effect clear @a", "effect give @a instant_health 1 4 true");
  }

  /** Stepping into a portal with an iron ingot and being turned back. */
  private void portal(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    buildPortal(at);
    run(
        "time set 2500",
        "clear @a",
        "item replace entity @a hotbar.0 with iron_ingot 12",
        "item replace entity @a hotbar.1 with raw_copper 20",
        "attribute @p camera_distance base set 4",
        look(x - 1.8, y + 2, z + 2.6, x + 0.5, y + 3.2, z + 0.6));
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    settle(80);
    run("execute as @a at @s run tp @s " + (x + 0.5) + " " + (y + 2) + " " + (z + 0.5) + " ~ ~");
    context.waitTicks(5);
    run(
        "execute as @a at @s run tp @s " + (x - 1.8) + " " + (y + 2) + " " + (z + 2.6) + " ~ ~");
    context.waitTicks(20);
    shot(false, "5-portal");
  }

  /** The grave a death leaves behind, with everything the player carried. */
  private void grave(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        "time set 10000",
        // Plants around the grave would show through its label.
        f(x - 5, y + 1, z - 4, x + 3, y + 3, z + 5, "air replace #minecraft:replaceable"),
        f(x - 5, y + 1, z - 4, x + 3, y + 3, z + 5, "air replace #minecraft:flowers"),
        "give @a iron_sword",
        "give @a bread 12",
        "give @a spruce_log 40",
        "spawnpoint @a " + (x - 3) + " " + (y + 1) + " " + (z + 2),
        tp(x + 0.5, y + 1, z + 0.5));
    settle(20);
    run("kill @a");
    context.waitTicks(60);
    camera(CameraType.FIRST_PERSON);
    run(
        "gamemode spectator @a",
        look(x + 2, y + 1.3, z - 0.4, x + 0.5, y + 1.8, z + 0.5));
    context.runOnClient(mc -> mc.options.fov().set(50));
    for (int turn = 0; turn < 16; turn += 4) {
      face(at.above(), turn);
      settle(40);
      shot(true, "9-grave-t" + turn);
    }
    context.runOnClient(mc -> mc.options.fov().set(70));
    run("gamemode survival @a");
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

  /** Freezing in a snowfall beside a cold camp: a lit fire would warm the player. */
  private void cold(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        "weather rain",
        "time set 10500",
        "effect clear @a",
        f(x + 4, y + 1, z + 2, x + 7, y + 3, z + 6, "air"),
        s(x + 5, y, z + 4, "cobblestone"),
        s(x + 5, y + 1, z + 4, "campfire[lit=false]"),
        s(x + 5, y + 1, z + 2, "stripped_spruce_log[axis=x]"),
        s(x + 6, y + 1, z + 2, "stripped_spruce_log[axis=x]"),
        s(x + 7, y + 1, z + 4, "stripped_spruce_log[axis=z]"),
        s(x + 7, y + 1, z + 5, "barrel[facing=up]"),
        s(x + 7, y + 2, z + 5, "snow[layers=2]"),
        "item replace entity @a armor.chest with leather_chestplate",
        "item replace entity @a armor.feet with leather_boots",
        "item replace entity @a hotbar.0 with torch 5",
        "attribute @p camera_distance base set 4.5",
        look(x, y + 1, z + 0.5, x + 5, y + 1.8, z + 0.5));
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    settle(140);
    run("thermoo temperature set @a -6000");
    context.waitTicks(15);
    run("effect clear @a");
    shot(false, "8-cold");
    run("weather clear", "clear @a");
  }

  /** A cog under sail along the coast, steered by the player. */
  private void ship() {
    BlockPos shore = find(b -> b.is(Biomes.BEACH));
    Berth berth = server.computeOnServer(s -> Berth.near(s.overworld(), shore));
    int seaLevel = server.computeOnServer(s -> s.overworld().getSeaLevel());
    run(
        "time set 1500",
        "gamemode survival @a",
        "attribute @p camera_distance base set 16",
        tp(berth.x(), seaLevel + 1, berth.z()));
    settle(20);
    run(
        "summon shippy-ships:spruce_cog "
            + berth.x()
            + " "
            + seaLevel
            + " "
            + berth.z()
            + " {Rotation:["
            + (berth.landYaw() + 90)
            + "f,0f]}");
    context.waitTicks(10);
    run("ride @p mount @e[type=shippy-ships:spruce_cog,limit=1]");
    camera(CameraType.THIRD_PERSON_BACK);
    context.getInput().holdKey(options -> options.keyUp);
    context.waitTicks(90);
    context.runOnClient(
        mc -> {
          mc.player.setYRot(berth.landYaw() + 35);
          mc.player.setXRot(12);
          mc.options.fov().set(84);
        });
    context.waitTicks(15);
    shot(true, "6-ship");
    context.getInput().releaseKey(options -> options.keyUp);
    context.runOnClient(mc -> mc.options.fov().set(70));
    run("ride @p dismount", "attribute @p camera_distance base reset");
    camera(CameraType.FIRST_PERSON);
  }

  /** The world map after walking the land around the longhouse. */
  private void map(BlockPos at) {
    run("gamemode spectator @a");
    for (int dx = -192; dx <= 192; dx += 128) {
      for (int dz = -128; dz <= 128; dz += 128) {
        run(tp(at.getX() + dx, at.getY() + 60, at.getZ() + dz));
        settle(50);
      }
    }
    run("gamemode survival @a", tp(at.getX() - 12, at.getY() + 2, at.getZ()));
    settle(40);
    context.getInput().pressKey(GLFW.GLFW_KEY_M);
    context.waitTicks(40);
    context.getInput().scroll(2);
    context.waitTicks(60);
    parkCursor(-200, -200);
    shot(false, "10-map");
  }

  private void run(String... commands) {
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

  /** Moves the cursor to a spot of the open screen that shows no tooltip or highlight. */
  private void parkCursor(double x, double y) {
    context.getInput().setCursorPos(x, y);
    context.waitTicks(10);
  }

  /** Stands at a spot with the eyes on a point: the command itself aims from the feet. */
  private static String look(double x, double y, double z, double atX, double atY, double atZ) {
    return tp(x, y, z) + " facing " + atX + " " + (atY - EYE_HEIGHT) + " " + atZ;
  }

  private static String tp(double x, double y, double z) {
    return "tp @a " + x + " " + y + " " + z;
  }

  private void settle(int ticks) {
    context.waitTicks(5);
    world.getClientLevel().waitForChunksRender();
    context.waitTicks(ticks);
  }

  private void shot(boolean hideHud, String name) {
    context.runOnClient(
        mc -> {
          mc.options.hideGui = hideHud;
          mc.getToastManager().clear();
          mc.gui.getChat().clearMessages(false);
        });
    context.waitTicks(2);
    context.takeScreenshot(TestScreenshotOptions.of("mineheim-" + name).disableCounterPrefix());
    context.runOnClient(mc -> mc.options.hideGui = false);
  }

  private BlockPos find(Predicate<Holder<Biome>> biome) {
    Pair<BlockPos, Holder<Biome>> found =
        server.computeOnServer(
            s -> s.overworld().findClosestBiome3d(biome, BlockPos.ZERO.atY(64), 6400, 32, 64));
    if (found == null) {
      throw new AssertionError("no matching biome near spawn for seed " + SEED);
    }
    return found.getFirst();
  }

  /** The ground block of a column: grass, not a log, leaf or plant. */
  private int top(int x, int z) {
    return server.computeOnServer(s -> ground(s.overworld(), x, z));
  }

  private static int ground(ServerLevel level, int x, int z) {
    level.getChunk(x >> 4, z >> 4);
    return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
  }

  /**
   * The flattest open ground of a biome within reach of a point and at least {@code apart} blocks
   * from it, by how far the columns of the area stray from its centre. Trees count as high columns.
   */
  private BlockPos clearing(
      Predicate<Holder<Biome>> biome,
      BlockPos near,
      int apart,
      int reach,
      int halfX,
      int halfZ) {
    return server.computeOnServer(
        s -> {
          ServerLevel level = s.overworld();
          BlockPos best = null;
          int bestScore = Integer.MAX_VALUE;
          for (int x = near.getX() - reach; x <= near.getX() + reach; x += 4) {
            for (int z = near.getZ() - reach; z <= near.getZ() + reach; z += 4) {
              if (Math.max(Math.abs(x - near.getX()), Math.abs(z - near.getZ())) < apart) {
                continue;
              }
              int y = ground(level, x, z);
              BlockPos centre = new BlockPos(x, y, z);
              if (!level.getBlockState(centre).is(Blocks.GRASS_BLOCK)
                  || !biome.test(level.getBiome(centre))) {
                continue;
              }
              int score = 0;
              for (int dx = -halfX; dx <= halfX && score < bestScore; dx += 2) {
                for (int dz = -halfZ; dz <= halfZ; dz += 2) {
                  level.getChunk((x + dx) >> 4, (z + dz) >> 4);
                  int height =
                      level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) - 1;
                  score += Math.abs(height - y);
                }
              }
              if (score < bestScore) {
                bestScore = score;
                best = centre;
              }
            }
          }
          if (best == null) {
            throw new AssertionError("no open ground near " + near);
          }
          return best;
        });
  }

  /** Deep water close to a shore, and the direction of the land from it. */
  private record Berth(int x, int z, float landYaw) {
    static Berth near(ServerLevel level, BlockPos shore) {
      for (int distance = 24; distance <= 96; distance += 8) {
        for (int step = 0; step < 16; step++) {
          double angle = step * Math.PI / 8;
          int x = shore.getX() + (int) Math.round(Math.cos(angle) * distance);
          int z = shore.getZ() + (int) Math.round(Math.sin(angle) * distance);
          if (deep(level, x, z)) {
            float yaw =
                (float) Math.toDegrees(Math.atan2(x - shore.getX(), shore.getZ() - z));
            return new Berth(x, z, yaw);
          }
        }
      }
      throw new AssertionError("no deep water near " + shore);
    }

    private static boolean deep(ServerLevel level, int x, int z) {
      for (int dx = -16; dx <= 16; dx += 8) {
        for (int dz = -16; dz <= 16; dz += 8) {
          level.getChunk((x + dx) >> 4, (z + dz) >> 4);
          if (level.getHeight(Heightmap.Types.OCEAN_FLOOR, x + dx, z + dz)
              > level.getSeaLevel() - 4) {
            return false;
          }
        }
      }
      return true;
    }
  }

  /**
   * A spruce longhouse, 17 by 9, its door in the west gable, with a hearth in the middle and a smoke
   * hole in the ridge.
   */
  private void buildLonghouse(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    // The yard: levelled ground, a path to the door, lantern posts, a woodpile, hay and flowers.
    run(
        f(x - 19, y - 4, z - 7, x + 10, y - 1, z + 10, "dirt"),
        f(x - 19, y, z - 7, x + 10, y, z + 10, "grass_block"),
        f(x - 19, y + 1, z - 7, x + 10, y + 6, z + 10, "air"),
        f(x - 10, y + 7, z - 6, x + 10, y + 13, z + 6, "air"));
    for (int[] flower : new int[][] {{-12, 5}, {-9, 6}, {-6, 8}, {-11, -4}, {-13, -5}, {-10, 8}}) {
      run(s(x + flower[0], y + 1, z + flower[1], "oxeye_daisy"));
      run(s(x + flower[0] + 1, y + 1, z + flower[1], "short_grass"));
    }
    for (int step = -20; step <= -9; step++) {
      for (int dz = -1; dz <= 1; dz++) {
        int px = x + step;
        int pz = z + dz + (step < -14 ? 1 : 0);
        run(s(px, top(px, pz), pz, "dirt_path"));
      }
    }
    for (int[] post : new int[][] {{-10, -2}, {-10, 2}, {-16, 3}}) {
      int px = x + post[0];
      int pz = z + post[1];
      int py = top(px, pz);
      run(s(px, py + 1, pz, "spruce_fence"), s(px, py + 2, pz, "spruce_fence"));
      run(s(px, py + 3, pz, "lantern"));
    }
    for (int[] log : new int[][] {{-3, 7}, {-2, 7}, {-1, 7}, {-3, 8}, {-2, 8}}) {
      int px = x + log[0];
      int pz = z + log[1];
      run(s(px, top(px, pz) + 1, pz, "spruce_log[axis=x]"));
    }
    run(s(x - 2, top(x - 2, z + 7) + 1, z + 7, "spruce_log[axis=x]"));
    for (int[] bale : new int[][] {{3, 7}, {4, 7}}) {
      int px = x + bale[0];
      int pz = z + bale[1];
      run(s(px, top(px, pz) + 1, pz, "hay_block[axis=x]"));
    }
    run(
        // A stone foundation down to the ground.
        f(x - 8, y - 4, z - 4, x + 8, y, z + 4, "cobblestone"),
        f(x - 7, y, z - 3, x + 7, y, z + 3, "spruce_planks"),
        // Walls on a stone course, then the timber frame.
        f(x - 8, y + 1, z - 4, x + 8, y + 1, z + 4, "cobblestone"),
        f(x - 8, y + 2, z - 4, x + 8, y + 3, z + 4, "spruce_planks"),
        f(x - 7, y + 1, z - 3, x + 7, y + 3, z + 3, "air"));
    for (int post = -8; post <= 8; post += 4) {
      run(
          f(x + post, y + 1, z - 4, x + post, y + 3, z - 4, "stripped_spruce_log"),
          f(x + post, y + 1, z + 4, x + post, y + 3, z + 4, "stripped_spruce_log"));
    }
    // Roof: stairs rise to the ridge, dark at the gable ends, with planks filling the gables.
    for (int k = 0; k <= 4; k++) {
      int ry = y + 3 + k;
      run(
          f(x - 9, ry, z - 5 + k, x + 9, ry, z - 5 + k, "dark_oak_stairs[facing=south]"),
          f(x - 9, ry, z + 5 - k, x + 9, ry, z + 5 - k, "dark_oak_stairs[facing=north]"),
          f(x - 8, ry, z - 5 + k, x + 8, ry, z - 5 + k, "spruce_stairs[facing=south]"),
          f(x - 8, ry, z + 5 - k, x + 8, ry, z + 5 - k, "spruce_stairs[facing=north]"));
      if (k > 0) {
        run(
            f(x - 8, ry, z - 4 + k, x - 8, ry, z + 4 - k, "spruce_planks"),
            f(x + 8, ry, z - 4 + k, x + 8, ry, z + 4 - k, "spruce_planks"));
      }
    }
    run(
        f(x - 9, y + 8, z, x + 9, y + 8, z, "dark_oak_slab"),
        s(x - 10, y + 8, z, "dark_oak_stairs[facing=west]"),
        s(x + 10, y + 8, z, "dark_oak_stairs[facing=east]"),
        // Smoke hole above the hearth.
        f(x, y + 7, z - 1, x, y + 8, z + 1, "air"),
        // Door, with a window over it, and windows along the sides.
        s(x - 8, y + 1, z, "spruce_door[facing=east,half=lower]"),
        s(x - 8, y + 2, z, "spruce_door[facing=east,half=upper]"),
        s(x - 8, y + 5, z, "yellow_stained_glass_pane"),
        s(x - 8, y + 2, z - 2, "yellow_stained_glass_pane"),
        s(x - 8, y + 2, z + 2, "yellow_stained_glass_pane"));
    for (int side = -1; side <= 1; side += 2) {
      for (int bay = -6; bay <= 6; bay += 4) {
        run(
            f(x + bay, y + 2, z + 4 * side, x + bay, y + 2, z + 4 * side, "yellow_stained_glass_pane"),
            s(
                x + bay,
                y + 1,
                z + 5 * side,
                "spruce_trapdoor[half=top,facing=" + (side < 0 ? "north" : "south") + "]"),
            s(x + bay, y + 2, z + 5 * side, "potted_fern"));
      }
    }
    run(
        // Hearth, and tie beams carrying lanterns.
        f(x - 1, y, z - 1, x + 1, y, z + 1, "cobblestone"),
        // Hay under the fire sends the smoke well above the roof.
        s(x, y, z, "hay_block"),
        s(x, y + 1, z, "campfire"),
        f(x - 4, y + 4, z - 3, x - 4, y + 4, z + 3, "stripped_spruce_log[axis=z]"),
        f(x + 4, y + 4, z - 3, x + 4, y + 4, z + 3, "stripped_spruce_log[axis=z]"),
        s(x - 4, y + 3, z, "lantern[hanging=true]"),
        s(x + 4, y + 3, z - 2, "lantern[hanging=true]"),
        s(x + 4, y + 3, z + 2, "lantern[hanging=true]"),
        // Benches and a rug by the fire.
        s(x - 1, y + 1, z + 3, "spruce_stairs[facing=south]"),
        s(x + 1, y + 1, z + 3, "spruce_stairs[facing=south]"),
        s(x - 1, y + 1, z - 3, "spruce_stairs[facing=north]"),
        s(x + 1, y + 1, z - 3, "spruce_stairs[facing=north]"),
        f(x + 2, y + 1, z - 1, x + 4, y + 1, z + 1, "red_carpet"),
        // Beds and stores at the far end.
        s(x + 6, y + 1, z - 2, "red_bed[facing=east,part=foot]"),
        s(x + 7, y + 1, z - 2, "red_bed[facing=east,part=head]"),
        s(x + 6, y + 1, z + 2, "red_bed[facing=east,part=foot]"),
        s(x + 7, y + 1, z + 2, "red_bed[facing=east,part=head]"),
        s(x + 7, y + 1, z, "chest[facing=west]"),
        s(x + 7, y + 1, z - 1, "barrel[facing=up]"),
        s(x + 7, y + 2, z - 1, "lantern"),
        s(x + 7, y + 1, z + 1, "barrel[facing=up]"),
        s(x + 7, y + 2, z + 1, "potted_red_tulip"),
        s(x + 7, y + 3, z, "red_wall_banner[facing=west]"),
        f(x + 4, y + 1, z + 3, x + 4, y + 2, z + 3, "bookshelf"),
        f(x + 4, y + 1, z - 3, x + 4, y + 2, z - 3, "bookshelf"),
        // Kitchen by the door.
        s(x - 6, y + 1, z - 3, "crafting_table"),
        s(x - 5, y + 1, z - 3, "farmersdelight:spruce_cabinet[facing=south]"),
        s(x - 6, y + 2, z - 3, "lantern"),
        s(x - 6, y + 1, z + 3, "smoker[facing=north]"),
        s(x - 6, y + 2, z + 3, "lantern"),
        s(x - 5, y + 1, z + 3, "barrel[facing=up]"),
        // Lamps on the sills, so the windows glow from outside.
        f(x - 7, y + 4, z - 1, x - 7, y + 4, z + 1, "stripped_spruce_log[axis=z]"),
        s(x - 7, y + 5, z, "lantern"));
    for (int side = -1; side <= 1; side += 2) {
      for (int[] lamp : new int[][] {{-7, 2}, {-2, 3}, {2, 3}, {6, 3}}) {
        run(
            s(x + lamp[0], y + 1, z + lamp[1] * side, "barrel[facing=up]"),
            s(x + lamp[0], y + 2, z + lamp[1] * side, "lantern"));
      }
    }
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
