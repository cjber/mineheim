package dev.cjber.mineheim.capture;

import com.mojang.datafixers.util.Pair;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Plays through a short MineHeim session in a generated world and saves the store and README
 * screenshots: a longhouse at dusk, its hearth, a meal and the Rested effect, a ship at sea, the
 * portal refusing metal and the world map.
 */
@SuppressWarnings("UnstableApiUsage")
public class Captures implements FabricClientGameTest {
  private static final String SEED = "mineheim";

  @Override
  public void runTest(ClientGameTestContext context) {
    try (TestSingleplayerContext world =
        context
            .worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(settings -> settings.setSeed(SEED))
            .create()) {
      TestServerContext server = world.getServer();
      context.getInput().resizeWindow(1920, 1080);
      world.getClientLevel().waitForChunksRender();
      for (String command :
          new String[] {
            "difficulty peaceful",
            "gamerule send_command_feedback false",
            "gamerule announce_advancements false",
            "gamerule advance_weather false",
            "weather clear",
            "gamerule advance_time false",
          }) {
        server.runCommand(command);
      }

      BlockPos home = surface(context, world, find(server, b -> b.is(Biomes.MEADOW) || b.is(Biomes.TAIGA)));
      buildLonghouse(server, home);
      int x = home.getX();
      int y = home.getY();
      int z = home.getZ();

      // Exterior at dusk, smoke rising through the roof.
      server.runCommand("time set 11900");
      server.runCommand("gamemode spectator @a");
      server.runCommand(tp(x - 16, y + 3, z + 13) + " facing " + x + " " + (y + 5) + " " + z);
      settle(context, world, 60);
      shot(context, true, "1-longhouse");

      // Inside by the hearth, survival HUD showing comfort.
      server.runCommand("time set 1000");
      server.runCommand("gamemode survival @a");
      server.runCommand(tp(x - 3, y + 1, z + 1) + " facing " + x + " " + (y + 1.5) + " " + z);
      server.runCommand("clear @a");
      server.runCommand("give @a cooked_salmon 8");
      server.runCommand("give @a bread 8");
      server.runCommand("give @a baked_potato 8");
      settle(context, world, 60);
      shot(context, false, "2-hearth");

      // Eat three foods, then rest until Rested.
      for (int slot = 0; slot < 3; slot++) {
        final int s = slot;
        context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(s));
        context.getInput().holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
        context.waitTicks(10);
      }
      context.waitTicks(20 * 22);
      shot(context, false, "3-rested");
      LocalPlayer player = context.computeOnClient(mc -> mc.player);
      context.setScreen(() -> new InventoryScreen(player));
      context.waitTicks(10);
      shot(context, false, "4-inventory");
      context.setScreen(() -> null);

      // Portal by the house refuses a player carrying iron. The camera looks back at the player
      // from the front so the portal and the refusal message are both in view.
      int px = x + 14;
      buildPortal(server, px, y, z);
      server.runCommand("give @a iron_ingot 12");
      server.runCommand("give @a raw_iron 20");
      context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(3));
      server.runCommand(tp(px + 0.5, y + 1, z) + " facing " + (px + 10) + " " + (y + 2) + " " + z);
      context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
      context.waitTicks(30);
      shot(context, false, "5-portal");
      context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

      // A cog at sea.
      BlockPos sea = find(server, b -> b.is(BiomeTags.IS_OCEAN));
      server.runCommand("gamemode spectator @a");
      server.runCommand(tp(sea.getX(), 80, sea.getZ()));
      settle(context, world, 20);
      int seaLevel = server.computeOnServer(s -> s.overworld().getSeaLevel());
      server.runCommand(
          "summon shippy-ships:spruce_cog " + sea.getX() + " " + seaLevel + " " + sea.getZ());
      server.runCommand("time set 2000");
      server.runCommand(
          tp(sea.getX() - 11, seaLevel + 5, sea.getZ() - 8)
              + " facing "
              + sea.getX()
              + " "
              + (seaLevel + 3)
              + " "
              + sea.getZ());
      settle(context, world, 80);
      shot(context, true, "6-ship");

      // The world map after the trip.
      server.runCommand("gamemode survival @a");
      server.runCommand(tp(x - 3, y + 1, z + 1));
      settle(context, world, 40);
      context.getInput().pressKey(GLFW.GLFW_KEY_M);
      context.waitTicks(60);
      shot(context, false, "7-map");
      context.setScreen(() -> null);

      // Xaero's World Map deadlocks the Fabric client gametest disconnect (the render thread waits
      // in IntegratedServer.halt while the server thread waits for the next test phase), so the
      // run ends here once every screenshot is saved.
      Runtime.getRuntime().halt(0);
    }
  }

  private static String tp(double x, double y, double z) {
    return "tp @a " + x + " " + y + " " + z;
  }

  private static void settle(ClientGameTestContext context, TestSingleplayerContext world, int ticks) {
    context.waitTicks(5);
    world.getClientLevel().waitForChunksRender();
    context.waitTicks(ticks);
  }

  private static void shot(ClientGameTestContext context, boolean hideHud, String name) {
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

  private static BlockPos find(TestServerContext server, Predicate<Holder<Biome>> biome) {
    Pair<BlockPos, Holder<Biome>> found =
        server.computeOnServer(
            s ->
                s.overworld()
                    .findClosestBiome3d(biome, BlockPos.ZERO.atY(64), 3200, 32, 64));
    if (found == null) {
      throw new AssertionError("no matching biome near spawn for seed " + SEED);
    }
    return found.getFirst();
  }

  /** Loads the column at pos and returns its top solid block. */
  private static BlockPos surface(
      ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
    TestServerContext server = world.getServer();
    server.runCommand("gamemode spectator @a");
    server.runCommand(tp(pos.getX(), 200, pos.getZ()));
    settle(context, world, 20);
    int top =
        server.computeOnServer(
            s ->
                s.overworld()
                    .getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
    return new BlockPos(pos.getX(), top - 1, pos.getZ());
  }

  /** A spruce longhouse, 13 by 9, with a central hearth and a smoke hole in the ridge. */
  private static void buildLonghouse(TestServerContext server, BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    String[] commands = {
      // Level pad: clear above, fill below, grass on top.
      f(x - 12, y + 1, z - 10, x + 20, y + 14, z + 10, "air"),
      f(x - 12, y - 4, z - 10, x + 20, y - 1, z + 10, "dirt"),
      f(x - 12, y, z - 10, x + 20, y, z + 10, "grass_block"),
      // Foundation and floor.
      f(x - 6, y, z - 4, x + 6, y, z + 4, "cobblestone"),
      f(x - 5, y, z - 3, x + 5, y, z + 3, "spruce_planks"),
      // Walls, then the frame.
      f(x - 6, y + 1, z - 4, x + 6, y + 4, z + 4, "spruce_planks"),
      f(x - 5, y + 1, z - 3, x + 5, y + 4, z + 3, "air"),
      f(x - 6, y + 1, z - 4, x - 6, y + 4, z - 4, "spruce_log"),
      f(x + 6, y + 1, z - 4, x + 6, y + 4, z - 4, "spruce_log"),
      f(x - 6, y + 1, z + 4, x - 6, y + 4, z + 4, "spruce_log"),
      f(x + 6, y + 1, z + 4, x + 6, y + 4, z + 4, "spruce_log"),
      f(x, y + 1, z - 4, x, y + 4, z - 4, "spruce_log"),
      f(x, y + 1, z + 4, x, y + 4, z + 4, "spruce_log"),
      f(x - 6, y + 4, z - 4, x + 6, y + 4, z - 4, "spruce_log[axis=x]"),
      f(x - 6, y + 4, z + 4, x + 6, y + 4, z + 4, "spruce_log[axis=x]"),
      // Windows and door.
      f(x - 3, y + 2, z - 4, x - 2, y + 3, z - 4, "glass_pane"),
      f(x + 2, y + 2, z - 4, x + 3, y + 3, z - 4, "glass_pane"),
      f(x - 3, y + 2, z + 4, x - 2, y + 3, z + 4, "glass_pane"),
      f(x + 2, y + 2, z + 4, x + 3, y + 3, z + 4, "glass_pane"),
      s(x - 6, y + 1, z, "spruce_door[facing=west,half=lower]"),
      s(x - 6, y + 2, z, "spruce_door[facing=west,half=upper]"),
      // Hearth.
      f(x - 1, y, z - 1, x + 1, y, z + 1, "cobblestone"),
      s(x, y + 1, z, "campfire"),
      // Furnishings.
      s(x + 4, y + 1, z + 2, "red_bed[facing=south,part=foot]"),
      s(x + 4, y + 1, z + 3, "red_bed[facing=south,part=head]"),
      s(x + 5, y + 1, z - 3, "crafting_table"),
      s(x + 4, y + 1, z - 3, "barrel[facing=up]"),
      s(x + 4, y + 2, z - 3, "lantern"),
      s(x - 5, y + 1, z - 3, "chest[facing=east]"),
      s(x - 5, y + 1, z + 3, "barrel[facing=up]"),
      s(x - 5, y + 2, z + 3, "potted_red_tulip"),
      s(x - 2, y + 1, z + 3, "spruce_stairs[facing=north]"),
      s(x + 2, y + 1, z + 3, "spruce_stairs[facing=north]"),
      s(x - 2, y + 1, z - 3, "bookshelf"),
      s(x - 2, y + 2, z - 3, "bookshelf"),
      f(x - 3, y + 1, z - 1, x - 2, y + 1, z + 1, "red_carpet"),
      s(x + 1, y + 2, z + 4, "red_wall_banner[facing=north]"),
      s(x - 1, y + 2, z - 4, "red_wall_banner[facing=south]"),
      s(x - 5, y + 3, z, "wall_torch[facing=east]"),
      s(x + 5, y + 3, z, "wall_torch[facing=west]"),
      // Outside: a woodpile and a path to the door.
      f(x - 10, y, z - 1, x - 7, y, z + 1, "dirt_path"),
      f(x + 7, y + 1, z - 3, x + 7, y + 2, z - 1, "spruce_log[axis=z]"),
    };
    for (String command : commands) {
      server.runCommand(command);
    }
    // Gabled roof along x: stairs step in towards the ridge, gable ends filled with planks.
    for (int k = 0; k <= 4; k++) {
      int ry = y + 5 + k;
      server.runCommand(f(x - 7, ry, z - 5 + k, x + 7, ry, z - 5 + k, "spruce_stairs[facing=south]"));
      server.runCommand(f(x - 7, ry, z + 5 - k, x + 7, ry, z + 5 - k, "spruce_stairs[facing=north]"));
      if (k < 4) {
        server.runCommand(f(x - 6, ry, z - 4 + k, x - 6, ry, z + 4 - k, "spruce_planks"));
        server.runCommand(f(x + 6, ry, z - 4 + k, x + 6, ry, z + 4 - k, "spruce_planks"));
      }
    }
    server.runCommand(f(x - 7, y + 9, z, x + 7, y + 9, z, "spruce_slab[type=bottom]"));
    // Smoke hole above the hearth.
    server.runCommand(f(x, y + 8, z - 1, x, y + 9, z + 1, "air"));
  }

  /** A lit nether portal facing along x, centred on (x, y, z). */
  private static void buildPortal(TestServerContext server, int x, int y, int z) {
    server.runCommand(f(x, y, z - 2, x, y + 4, z + 1, "obsidian"));
    server.runCommand(f(x, y + 1, z - 1, x, y + 3, z, "nether_portal[axis=z]"));
  }

  private static String f(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
    return "fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + block;
  }

  private static String s(int x, int y, int z, String block) {
    return "setblock " + x + " " + y + " " + z + " " + block;
  }
}
