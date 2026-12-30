package dev.cjber.mineheim.capture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Plays through a short Mineheim session on a fjord homestead built into a generated world and
 * saves the store and README screenshots, one scene per feature. The scenes with HUD screens and
 * the first-launch look run with the shader off; the scenic ones run with the bundled shader on.
 */
@SuppressWarnings("UnstableApiUsage")
public class Captures implements FabricClientGameTest {
  /** View distance in chunks, wide enough for the far views across the sea. */
  private static final int RENDER_DISTANCE = 24;

  private static final String SEED = "fjord";
  // Waiting is quicker in a small window; most shots are taken at 1920x1080.
  static final int FAST_WIDTH = 480;
  static final int FAST_HEIGHT = 270;
  static final double EYE_HEIGHT = 1.62;
  private static final int HALL_X = Homestead.WEST + 2;
  private static final String SHIELD =
      "shield[base_color=red,banner_patterns=[{pattern:half_vertical,color:black},{pattern:cross,color:white}]]";

  private ClientGameTestContext context;
  private TestServerContext server;

  @Override
  public void runTest(ClientGameTestContext context) {
    this.context = context;
    String playtest = System.getenv("CAPTURE_PLAYTEST");
    if (playtest != null && playtest.startsWith("start:")) {
      end(() -> new Start(this, context).run(playtest.substring("start:".length())));
    }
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
            mc.options.renderDistance().set(RENDER_DISTANCE);
            mc.options.simulationDistance().set(8);
            mc.options.entityDistanceScaling().set(5.0);
            mc.options.bobView().set(false);
            // The view would widen with the walking speed the skills scene gives.
            mc.options.fovEffectScale().set(0.0);
            // The server sends only as many chunks as the client last told it to.
            mc.options.broadcastOptions();
          });
      boolean systems = playtest != null && playtest.startsWith("systems");
      if (playtest != null && !playtest.isEmpty() && !systems) {
        end(() -> new Playtest(this, context, server).run(playtest));
      }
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

      String film = System.getenv("CAPTURE_FILM");
      end(
          () -> {
            if (systems) {
              // "systems" plays them all, "systems:raid,forge" those two.
              new Systems(this, context, server)
                  .run(playtest.substring("systems".length()).replaceFirst("^:", ""));
            } else if (film == null || film.isEmpty()) {
              scenes();
            } else {
              new Film(this, context).shoot(film);
            }
          });
    }
  }

  /**
   * Runs the last part and stops the game, failing if it threw. Xaero's World Map deadlocks the
   * Fabric client gametest disconnect: the render thread waits in IntegratedServer.halt while the
   * server thread waits for the next test phase.
   */
  private static void end(Runnable last) {
    try {
      last.run();
    } catch (Throwable failure) {
      failure.printStackTrace();
      Runtime.getRuntime().halt(1);
    }
    Runtime.getRuntime().halt(0);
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
    if (scene("smithy")) {
      smithy();
    }

    shaders(true);
    if (scene("homestead")) {
      view("1-homestead", 12200, 2913, 75, 1825, 2961, 77, 1813);
      view("6-ship", 12200, 2937, 65.5, 1843, 2963, 72, 1816);
      header();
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
    if (scene("stars")) {
      stars();
    }
    if (scene("altar")) {
      altar();
    }
    if (scene("raid")) {
      raid();
    }
    if (scene("gates")) {
      gates();
    }
    if (scene("map")) {
      map();
    }
    // After the other homestead scenes, as it turns the homestead's bank snowy.
    if (scene("cold")) {
      cold();
    }
    // Far views run after the homestead scenes, as they move the camera away.
    if (scene("island")) {
      island();
    }
    if (scene("serpent")) {
      serpent();
    }
    if (scene("ore")) {
      ore();
    }
    if (scene("cog")) {
      unfinishedCog();
    }
  }

  /**
   * Whether a scene runs: all of them, or only those named by CAPTURE_ONLY, split by commas. The
   * visual proof tool names a scene by its image, such as mineheim-11-mead.
   */
  private static boolean scene(String name) {
    String only = System.getenv("CAPTURE_ONLY");
    return only == null
        || only.isEmpty()
        || List.of(only.replaceAll("mineheim-\\d+-", "").split(",")).contains(name);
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
        "give @a glass_bottle",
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
    // 1728x972 fits three full skill rows at GUI scale four. Resizing clears the amount, so type
    // once the resize has reached the screen.
    context.getInput().resizeWindow(1728, 972);
    context.waitTicks(5);
    typeAmount("100");
    frame("mineheim-7-skills", true, 1728, 972, 1727, 971);
    context.setScreen(() -> null);
  }

  private void typeAmount(String amount) {
    context.runOnClient(
        mc -> {
          for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof EditBox box) {
              box.setValue(amount);
            }
          }
        });
  }

  /** A sea serpent risen beside a cog on the deep water west of the homestead, stopped mid-hunt. */
  private void serpent() {
    double x = 2822.5;
    double z = 1815.5;
    run(
        "gamemode spectator @a",
        "time set 16500",
        "weather clear",
        tp(x, 66, z),
        "effect give @a resistance infinite 255 true");
    settle(40);
    run(
        "kill @e[type=!player]",
        "summon shippy-ships:spruce_cog %s 63 %s {Tags:[ship],Rotation:[0f,0f],OpenSail:1f,SailColor:0,SailPattern:4,PatternColor:14}"
            .formatted(x, z),
        "gamemode survival @a");
    context.waitTicks(20);
    run(
        "ride @p mount @e[tag=ship,limit=1]",
        "summon mineheim_wilds:serpent %s 52 %s {Tags:[serpent]}".formatted(x + 14, z));
    risen();
    server.runOnServer(s -> s.tickRateManager().setFrozen(true));
    Vec3 ship = server.computeOnServer(s -> tagged(s.overworld(), "ship").position());
    Vec3 head = server.computeOnServer(s -> tagged(s.overworld(), "serpent").position());
    Vec3 out = head.subtract(ship).multiply(1, 0, 1).normalize();
    Vec3 across = new Vec3(-out.z, 0, out.x);
    run("ride @p dismount");
    float yaw = (float) Math.toDegrees(Math.atan2(-out.x, out.z));
    server.runOnServer(
        s -> {
          Homestead homestead = new Homestead(s);
          homestead.raider(ship.x, ship.y + 2.1, ship.z + 1.6, yaw, "iron", "iron_axe");
          homestead.raider(ship.x, ship.y + 2.1, ship.z - 1.6, yaw, "chainmail", "bow");
        });
    Vec3 eye = ship.add(out.scale(-10)).add(across.scale(9));
    Vec3 at = ship.lerp(head, 0.5);
    // The low sun is behind the camera, whichever side the serpent rose on.
    view("23-serpent", out.x > 0 ? 12550 : 23450, eye.x, ship.y + 4, eye.z, at.x, ship.y + 3.2, at.z);
    server.runOnServer(s -> s.tickRateManager().setFrozen(false));
    run("kill @e[type=!player]", "effect clear @a");
  }

  /** Waits until the serpent stands still over the water, its head held high. */
  private void risen() {
    double last = 0;
    int still = 0;
    for (int waited = 0; still < 10; waited++) {
      if (waited == 1200) {
        throw new AssertionError("the serpent did not rise beside the cog");
      }
      context.waitTicks(1);
      double y = server.computeOnServer(s -> tagged(s.overworld(), "serpent").getY());
      still = y > Homestead.DECK && Math.abs(y - last) < 0.05 ? still + 1 : 0;
      last = y;
    }
  }

  private static Entity tagged(ServerLevel level, String tag) {
    for (Entity entity : level.getAllEntities()) {
      if (entity.entityTags().contains(tag)) {
        return entity;
      }
    }
    throw new AssertionError("nothing tagged " + tag);
  }

  /**
   * A cog half built at the end of the jetty, its builder and the hand working at it seen through the
   * hull. It runs last, and takes the moored cog away.
   */
  private void unfinishedCog() {
    int x = Homestead.JETTY;
    int y = Homestead.DECK + 1;
    int z = Homestead.JETTY_END - 4;
    String builder = x + " " + y + " " + z;
    run(
        "gamemode survival @a",
        "time set 9000",
        "weather clear",
        "tp @p " + (x + 0.5) + " " + y + " " + (z - 2.5) + " 0 30");
    // The jetty's chunks must load before its entities can be cleared and the builder placed.
    settle(40);
    run(
        // Nothing left over from the other scenes stands on the jetty or moors beside it.
        "kill @e[type=!player]",
        "setblock " + builder + " shippy-ships:cog_builder[facing=north]",
        "item replace entity @a hotbar.0 with spruce_log");
    select(0);
    context.runOnClient(mc -> mc.options.fov().set(70));
    settle(40);
    context.getInput().pressKey(options -> options.keyUse);
    context.waitTicks(10);
    run(
        "data merge block " + builder + " {step:3,progress:9999}",
        "item replace entity @a hotbar.0 with iron_nugget 16");
    context.waitTicks(10);
    context.getInput().pressKey(options -> options.keyUse);
    settle(40);
    // Without the shader, whose shadows black out the builder under the hull.
    shaders(false);
    run("tp @p " + (x + 1.5) + " " + y + " " + (z - 4.5) + " 12 18");
    context.runOnClient(mc -> mc.options.fov().set(80));
    settle(40);
    frame("mineheim-14-cog", true, 1920, 1080, -1, -1);
  }

  /** A fight at the longhouse door at dusk, seen from behind, the stamina bar half spent. */
  private void stamina() {
    double px = 2934.5;
    double pz = 1801.5;
    int ground = standGround((int) Math.floor(px), (int) Math.floor(pz));
    double tx = Homestead.WEST + 0.5;
    double ty = Homestead.FLOOR + 2;
    double tz = Homestead.RIDGE + 0.5;
    // The enemy stands on the path to the player's right, so the two show apart.
    double foeX = 2936.5;
    double foeZ = 1803.5;
    int foe = standGround((int) Math.floor(foeX), (int) Math.floor(foeZ));
    float foeYaw = (float) Math.toDegrees(Math.atan2(-(px - foeX), pz - foeZ));
    run(
        "time set 12900",
        "weather clear",
        // Nothing in the off hand, so the shield does not cover the enemy.
        "item replace entity @a weapon.offhand with air",
        "item replace entity @a hotbar.0 with iron_axe",
        // Bushes and leaves around the path would fill the corner of the frame.
        f((int) Math.floor(px) - 7, ground - 1, (int) Math.floor(pz) - 7,
            (int) Math.floor(px) + 7, ground + 10, (int) Math.floor(pz) + 7,
            "air replace #minecraft:leaves"),
        "attribute @p camera_distance base set 4.0",
        look(px, ground + 1, pz, tx, ty, tz));
    select(0);
    context.runOnClient(mc -> mc.options.fov().set(72));
    camera(CameraType.THIRD_PERSON_BACK);
    settle(40);
    // Jump until about half the bar is spent.
    for (int round = 0; round < 60 && staminaLeft() > 0.45f; round++) {
      context.getInput().holdKeyFor(options -> options.keyJump, 10);
    }
    run(
        "summon zombie " + foeX + " " + (foe + 1) + " " + foeZ
            + " {NoAI:1b,Rotation:[" + foeYaw + "f,0f],"
            + "equipment:{mainhand:{id:\"minecraft:iron_axe\"}}}");
    context.waitTicks(16);
    run("swing @e[type=zombie] mainhand");
    shot("4-stamina", true);
    run(
        "kill @e[type=zombie]",
        "item replace entity @a weapon.offhand with " + SHIELD,
        "attribute @p camera_distance base reset");
    context.runOnClient(mc -> mc.options.fov().set(70));
    camera(CameraType.FIRST_PERSON);
  }

  /** The ground under a player's feet, below the longhouse's overhanging roof. */
  private int standGround(int x, int z) {
    return server.computeOnServer(
        s -> {
          ServerLevel level = s.overworld();
          for (int y = 73; y > 35; y--) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            if (!state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.FLOWERS) && !state.is(BlockTags.LOGS)) {
              return y;
            }
          }
          return 60;
        });
  }

  /**
   * Two islands across open sea in the afternoon, seen from above with the cog under sail between
   * them. Sunset haze hides the far island at this distance.
   */
  private void island() {
    run(
        "summon shippy-ships:spruce_cog 3266 63 1388"
            + " {Rotation:[90f,0f],OpenSail:1f,SailColor:0,SailPattern:4,PatternColor:14}",
        "gamemode spectator @a",
        "time set 9000",
        "weather clear",
        look(3250, 118, 1300, 3310, 78, 1620));
    // The cold scene leaves the camera behind the player, where a spectator shows as a floating head.
    camera(CameraType.FIRST_PERSON);
    context.runOnClient(mc -> mc.options.fov().set(64));
    // The far island is a new area, so wait for the land to the horizon to load and mesh.
    horizon();
    drawn();
    shot("12-island-coast", false);
  }

  /**
   * A real generated copper vein in a taiga cave, found by scanning the loaded blocks around a
   * spot in the Black Forest tier and framed first person, lit by a placed torch.
   */
  private void ore() {
    CopperView view = copper();
    BlockPos stand = view.stand();
    run(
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
        look(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5,
            view.target().x, view.target().y, view.target().z));
    select(0);
    camera(CameraType.FIRST_PERSON);
    context.runOnClient(mc -> mc.options.fov().set(72));
    settle(40);
    shot("13-copper-ore", true);
  }

  /**
   * Finds the copper vein in the Black Forest tier, lights it with a torch and returns where to stand
   * and look.
   */
  CopperView copper() {
    BlockPos spot = new BlockPos(2216, 120, 40);
    run("gamemode spectator @a", tp(spot.getX() + 0.5, 120, spot.getZ() + 0.5));
    context.waitTicks(200);
    drawn();
    CopperView view = server.computeOnServer(s -> planCopper(s.overworld(), spot));
    // The cold scene leaves the player freezing, which frosts the screen's edges.
    run("thermoo temperature set @a 0");
    if (view.torch() != null) {
      run(s(view.torch().getX(), view.torch().getY(), view.torch().getZ(), "torch"));
    }
    return view;
  }


  record CopperView(BlockPos stand, Vec3 target, BlockPos torch) {}

  private static CopperView planCopper(ServerLevel level, BlockPos spot) {
    int chunkX = Math.floorDiv(spot.getX(), 16);
    int chunkZ = Math.floorDiv(spot.getZ(), 16);
    List<BlockPos> exposed = new ArrayList<>();
    BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    for (int dx = -5; dx <= 5; dx++) {
      for (int dz = -5; dz <= 5; dz++) {
        LevelChunk chunk = level.getChunk(chunkX + dx, chunkZ + dz);
        for (int lx = 0; lx < 16; lx++) {
          for (int lz = 0; lz < 16; lz++) {
            int x = (chunkX + dx) * 16 + lx;
            int z = (chunkZ + dz) * 16 + lz;
            for (int y = 0; y <= 112; y++) {
              pos.set(x, y, z);
              if (!chunk.getBlockState(pos).is(Blocks.COPPER_ORE)) {
                continue;
              }
              BlockPos base = pos.immutable();
              for (Direction dir : Direction.values()) {
                if (level.getBlockState(base.relative(dir)).isAir()) {
                  exposed.add(base);
                  break;
                }
              }
            }
          }
        }
      }
    }
    record Cluster(BlockPos pos, int count, int ymax, int surface, int score) {}
    List<Cluster> clusters = new ArrayList<>();
    for (BlockPos p : exposed) {
      int count = 0;
      int ymax = p.getY();
      for (BlockPos q : exposed) {
        if (q.distSqr(p) <= 64) {
          count++;
          ymax = Math.max(ymax, q.getY());
        }
      }
      int sky = 999;
      int sky0 = 0;
      for (Direction dir : Direction.values()) {
        BlockPos air = p.relative(dir);
        if (!level.getBlockState(air).isAir()) {
          continue;
        }
        int distance = skyDistance(level, air);
        if (distance == 0) {
          sky0++;
        }
        sky = Math.min(sky, distance);
      }
      int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ());
      int score = count * 10 - (sky > 20 ? 400 : sky * 3)
          - Math.max(0, surface - ymax - 24) * 3 + sky0 * 2;
      clusters.add(new Cluster(p, count, ymax, surface, score));
    }
    clusters.sort(Comparator.comparingInt(Cluster::count).reversed());
    List<Cluster> chosen = new ArrayList<>();
    for (Cluster cluster : clusters) {
      boolean apart = true;
      for (Cluster other : chosen) {
        if (other.pos().distSqr(cluster.pos()) < 28 * 28) {
          apart = false;
          break;
        }
      }
      if (!apart) {
        continue;
      }
      chosen.add(cluster);
      if (chosen.size() >= 24) {
        break;
      }
    }
    Cluster best = null;
    for (Cluster cluster : chosen) {
      if (best == null || cluster.score() > best.score()) {
        best = cluster;
      }
    }
    if (best == null) {
      throw new AssertionError("no exposed copper vein near the taiga spot");
    }
    BlockPos center = best.pos();
    List<BlockPos> near = new ArrayList<>();
    for (BlockPos q : exposed) {
      if (q.distSqr(center) <= 64) {
        near.add(q);
      }
    }
    if (near.size() > 48) {
      near.sort(Comparator.comparingDouble(q -> q.distSqr(center)));
      near = new ArrayList<>(near.subList(0, 48));
    }
    List<Vec3> targets = new ArrayList<>();
    for (BlockPos q : near) {
      targets.add(new Vec3(q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5));
    }
    record Ranked(BlockPos stand, Vec3 target, double score) {}
    List<Ranked> views = new ArrayList<>();
    int sx = center.getX();
    int sy = center.getY();
    int sz = center.getZ();
    for (int x = sx - 6; x <= sx + 6; x++) {
      for (int z = sz - 6; z <= sz + 6; z++) {
        for (int y = sy - 4; y <= sy + 5; y++) {
          BlockPos stand = new BlockPos(x, y, z);
          if (!level.getBlockState(stand).isAir()
              || !level.getBlockState(stand.above()).isAir()
              || !level.getBlockState(stand.below()).isSolid()) {
            continue;
          }
          Vec3 eye = new Vec3(x + 0.5, y + 1.62, z + 0.5);
          int visible = 0;
          double sumX = 0;
          double sumY = 0;
          double sumZ = 0;
          for (Vec3 target : targets) {
            if (visible(level, eye, target)) {
              visible++;
              sumX += target.x;
              sumY += target.y;
              sumZ += target.z;
            }
          }
          if (visible < 3) {
            continue;
          }
          Vec3 target = new Vec3(sumX / visible, sumY / visible, sumZ / visible);
          double distance = eye.distanceTo(target);
          if (distance < 2.0 || distance > 7.0) {
            continue;
          }
          double score = visible * 10.0 - Math.abs(distance - 3.6) * 4.0;
          views.add(new Ranked(stand, target, score));
        }
      }
    }
    views.sort(Comparator.comparingDouble(Ranked::score).reversed());
    if (views.isEmpty()) {
      throw new AssertionError("no standable view of the copper vein");
    }
    Ranked bestView = views.getFirst();
    BlockPos torch = findTorch(level, bestView.stand(), bestView.target(), near, center);
    return new CopperView(bestView.stand(), bestView.target(), torch);
  }

  private static boolean isSky(ServerLevel level, BlockPos air) {
    for (int y = air.getY() + 1; y <= Math.min(level.getMaxY(), 180); y++) {
      if (!level.getBlockState(new BlockPos(air.getX(), y, air.getZ())).isAir()) {
        return false;
      }
    }
    return true;
  }

  private static int skyDistance(ServerLevel level, BlockPos start) {
    if (isSky(level, start)) {
      return 0;
    }
    Set<BlockPos> seen = new HashSet<>();
    ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    ArrayDeque<Integer> distances = new ArrayDeque<>();
    queue.add(start);
    distances.add(0);
    seen.add(start);
    while (!queue.isEmpty()) {
      BlockPos at = queue.poll();
      int distance = distances.poll();
      if (distance >= 28) {
        continue;
      }
      for (Direction dir : Direction.values()) {
        BlockPos next = at.relative(dir);
        if (!seen.add(next) || !level.getBlockState(next).isAir()) {
          continue;
        }
        if (isSky(level, next)) {
          return distance + 1;
        }
        queue.add(next);
        distances.add(distance + 1);
      }
    }
    return 999;
  }

  private static boolean visible(ServerLevel level, Vec3 from, Vec3 to) {
    Vec3 delta = to.subtract(from);
    double length = delta.length();
    int steps = (int) (length / 0.12) + 1;
    for (int i = 1; i < steps; i++) {
      double distance = length * i / steps;
      if (length - distance < 0.55) {
        break;
      }
      Vec3 point = from.add(delta.scale((double) i / steps));
      BlockState state = level.getBlockState(BlockPos.containing(point.x, point.y, point.z));
      if (state.isSolid()) {
        return false;
      }
    }
    return true;
  }

  private static BlockPos findTorch(ServerLevel level, BlockPos stand, Vec3 target,
      List<BlockPos> near, BlockPos center) {
    Vec3 eye = new Vec3(stand.getX() + 0.5, stand.getY() + 1.62, stand.getZ() + 0.5);
    BlockPos best = null;
    double bestScore = Double.MAX_VALUE;
    for (BlockPos ore : near) {
      for (Direction dir : Direction.Plane.HORIZONTAL) {
        BlockPos cell = ore.relative(dir);
        if (!level.getBlockState(cell).isAir()
            || !level.getBlockState(cell.below()).isSolid()
            || cell.equals(stand) || cell.equals(stand.above())) {
          continue;
        }
        if (blocksView(cell, eye, target)) {
          continue;
        }
        double score = Math.abs(cell.getY() - (center.getY() - 1)) * 2.0
            + cell.distSqr(stand) * 0.15
            - ore.distSqr(center) * 0.02;
        if (score < bestScore) {
          bestScore = score;
          best = cell;
        }
      }
    }
    if (best != null) {
      return best;
    }
    for (Direction dir : Direction.Plane.HORIZONTAL) {
      BlockPos cell = stand.relative(dir);
      if (!level.getBlockState(cell).isAir()
          || !level.getBlockState(cell.below()).isSolid()
          || blocksView(cell, eye, target)) {
        continue;
      }
      return cell;
    }
    return null;
  }

  private static boolean blocksView(BlockPos torch, Vec3 eye, Vec3 target) {
    Vec3 mid = eye.add(target).scale(0.5);
    return torch.distToCenterSqr(mid.x, mid.y + 0.2, mid.z) < 1.6;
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

  /** A linked wooden portal by the path to the longhouse, at dusk, its name on the beam. */
  private void gates() {
    int x = Homestead.WEST - 7;
    int z = Homestead.RIDGE - 5;
    int y = Homestead.FLOOR + 1;
    server.runOnServer(s -> new Homestead(s).portalYard(x, z));
    woodenPortal(x, y, z, "Homestead");
    woodenPortal(x, y, z - 40, "Homestead");
    settle(60);
    run(
        "kill @e[type=item]",
        // The smith, who stands in the way.
        "kill @e[type=mannequin,x=%d,y=%d,z=%d,distance=..5]".formatted(x - 7, y, z + 4));
    view("15-portals", 12300, x - 7, y + 2, z + 4, x + 1.5, y + 1.9, z + 1.6);
  }

  /** A worn sword on the forge with the iron for its next level, then the smithy at dusk. */
  private void smithy() {
    server.runOnServer(s -> new Homestead(s).smithy());
    run("kill @e[type=item]");
    BlockPos forge =
        new BlockPos(Homestead.SMITHY + 4, Homestead.FLOOR + 1, Homestead.SMITHY_BACK + 1);
    run(
        "gamemode survival @a",
        "clear @a",
        "time set 12300",
        look(forge.getX() + 0.5, forge.getY(), forge.getZ() + 2.5,
            forge.getX() + 0.5, forge.getY() + 0.8, forge.getZ() + 0.5),
        "item replace entity @a hotbar.0 with iron_ingot 9",
        "item replace entity @a hotbar.1 with copper_ingot 14",
        "item replace entity @a hotbar.2 with bow[damage=120]",
        "item replace entity @a hotbar.3 with torch 32");
    settle(40);
    context.getInput().pressKey(options -> options.keyUse);
    context.waitTicks(10);
    server.runOnServer(
        s ->
            s.getPlayerList().getPlayers().getFirst().containerMenu.getSlot(0).set(sword()));
    context.waitTicks(10);
    shot("17-forge", true, 1919, 420);
    context.setScreen(() -> null);

    shaders(true);
    double x = forge.getX();
    double y = forge.getY();
    double z = forge.getZ();
    view("16-smithy", 12300, x - 3, y + 1.6, z + 15, x + 2, y + 3.8, z + 4);
    cart();
  }

  /** A hand cart of ore, hitched with H and pulled from the longhouse door to the smithy. */
  private void cart() {
    int y = Homestead.FLOOR + 1;
    double z = Homestead.RIDGE + 0.5;
    dress();
    run(
        "gamemode survival @a",
        "item replace entity @a weapon.mainhand with air",
        "item replace entity @a weapon.offhand with air",
        "time set 12200",
        "summon usefulcarts:hand_cart %s %d %s {Rotation:[90f,0f],WoodType:spruce,Items:[%s]}"
            .formatted(Homestead.WEST - 2.5, y, z, cartload()),
        look(Homestead.WEST - 4.5, y, z, Homestead.SMITHY, y + EYE_HEIGHT, z));
    settle(20);
    context.getInput().pressKey(GLFW.GLFW_KEY_H);
    context.waitTicks(5);
    // Walked to a spot, not for a time: the player's speed depends on food and rest.
    context.getInput().holdKey(options -> options.keyUp);
    for (int tick = 0; cartX() > Homestead.SMITHY + 1.8; tick++) {
      if (tick == 200) {
        throw new AssertionError("the hand cart did not follow the player to the smithy");
      }
      context.waitTicks(1);
    }
    context.getInput().releaseKey(options -> options.keyUp);
    context.waitTicks(10);
    // Turned aside, so the cart shows past the player's shoulder.
    context.runOnClient(
        mc -> {
          mc.player.setYRot(35);
          mc.player.setXRot(-15);
          mc.options.fov().set(54);
        });
    camera(CameraType.THIRD_PERSON_FRONT);
    run("attribute @p camera_distance base set 5");
    drawn();
    shot("18-cart", false);
    run("attribute @p camera_distance base reset");
    camera(CameraType.FIRST_PERSON);
    context.getInput().pressKey(GLFW.GLFW_KEY_H);
    run("kill @e[type=usefulcarts:hand_cart]", "kill @e[type=item]");
  }

  /** Blocks of raw iron and coal in every slot of a hand cart. */
  private static String cartload() {
    List<String> slots = new ArrayList<>();
    for (int slot = 0; slot < 27; slot++) {
      String block = slot % 3 == 2 ? "coal_block" : "raw_iron_block";
      slots.add("{Slot:%db,id:%s,count:64}".formatted(slot, block));
    }
    return String.join(",", slots);
  }

  private double cartX() {
    return server.computeOnServer(
        s -> {
          for (Entity entity : s.overworld().getAllEntities()) {
            if (EntityType.getKey(entity.getType()).getPath().equals("hand_cart")) {
              return entity.getX();
            }
          }
          throw new AssertionError("no hand cart");
        });
  }

  /** An iron sword worn down to a third. */
  private static ItemStack sword() {
    ItemStack sword = new ItemStack(Items.IRON_SWORD);
    sword.setDamageValue(sword.getMaxDamage() * 2 / 3);
    return sword;
  }

  /** Stepping into a portal in a ring of standing stones with iron, and being turned back. */
  private void portal() {
    BlockPos site = ring();
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    run(
        "gamemode survival @a",
        "time set 12300",
        "item replace entity @a hotbar.0 with iron_ingot 12",
        "item replace entity @a hotbar.1 with raw_copper 20",
        "attribute @p camera_distance base set 4",
        // Beside the portal rather than in front of it, so the lit frame shows next to the player.
        look(x - 1.5, y + 2, z + 2.5, x + 6, y + 3, z + 1.7));
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    settle(80);
    run("execute as @a at @s run tp @s " + (x + 0.5) + " " + (y + 2) + " " + (z + 0.5) + " ~ ~");
    context.waitTicks(5);
    run(
        "execute as @a at @s run tp @s " + (x - 1.5) + " " + (y + 2) + " " + (z + 2.5) + " ~ ~");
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
    fell(site, 9);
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

  /** Clears every tree within a square around a spot. */
  private void fell(BlockPos site, int radius) {
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    for (String part : List.of("logs", "leaves")) {
      run(
          f(x - radius, y + 1, z - radius, x + radius, y + 40, z + radius,
              "air replace #minecraft:" + part));
    }
    run("kill @e[type=item]");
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
    context.runOnClient(
        mc -> {
          mc.options.renderDistance().set(RENDER_DISTANCE);
          mc.options.broadcastOptions();
        });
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

  /** A two-star revenant and its plain companion coming through the spruce at nightfall. */
  private void stars() {
    BlockPos site = server.computeOnServer(s -> clearing(s.overworld(), 2955, 1745, 5, false));
    int x = site.getX();
    int y = site.getY();
    int z = site.getZ();
    // Trees and plants would stand between the player and the mob.
    fell(site, 5);
    run(
        "time set 12700",
        "gamemode survival @a",
        "clear @a",
        f(x - 3, y + 1, z - 3, x + 3, y + 4, z + 5, "air replace #minecraft:replaceable"),
        f(x - 3, y + 1, z - 3, x + 3, y + 4, z + 5, "air replace #minecraft:flowers"),
        "item replace entity @a hotbar.0 with iron_axe",
        "item replace entity @a hotbar.1 with bread 7",
        "item replace entity @a hotbar.2 with torch 24",
        "item replace entity @a weapon.offhand with shield",
        s(x + 2, top(x + 2, z + 1) + 1, z + 1, "lantern"),
        look(x + 0.5, top(x, z + 4) + 1, z + 4.5, x + 0.5, y + 2.2, z + 0.5));
    dress();
    select(0);
    run(revenant(x + 0.5, y + 1, z + 0.5, 2), revenant(x - 2.5, top(x - 3, z - 3) + 1, z - 2.5, 0));
    context.runOnClient(mc -> mc.options.fov().set(60));
    drawn();
    shot("19-stars", true);
    run("kill @e[type=graveyard:revenant]");
  }

  /** The last wave of a Meadows raid coming up the yard, two of the crew before the longhouse door. */
  private void raid() {
    server.runOnServer(s -> new Homestead(s).smithy());
    int y = Homestead.FLOOR + 1;
    double x = Homestead.WEST;
    double z = Homestead.RIDGE + 0.5;
    int time = 12550;
    run(
        "kill @e[type=item]",
        "kill @e[tag=raider]",
        "time set " + time,
        "gamemode survival @a",
        look(x - 3, y, z, x - 8, y + 1.2, z));
    settle(20);
    run("execute at @p run mineheim raid start meadows");
    for (int wave = 1; wave <= 3; wave++) {
      for (int waited = 0; server.computeOnServer(s -> halted(s.overworld())).isEmpty(); waited++) {
        if (waited == 200) {
          throw new AssertionError("wave " + wave + " of the raid did not come");
        }
        context.waitTicks(5);
      }
      if (wave < 3) {
        killWave();
        context.waitTicks(30);
      }
    }
    // The banner bearer in front, the others spread out behind.
    double[][] spots = {{-7, 0.4}, {-8.3, 2.2}, {-8.7, -1.4}, {-9.9, 0.9}, {-10.7, 2.9}, {-11.3, -0.8}};
    server.runOnServer(
        s -> {
          List<Mob> raiders = halted(s.overworld());
          for (int i = 0; i < raiders.size(); i++) {
            double[] spot = spots[i % spots.length];
            Mob mob = raiders.get(i);
            // The bearer is turned a little, to show the banner.
            float yaw = i == 0 ? -40 : -90;
            mob.snapTo(x + spot[0], y, z + spot[1], yaw, 0);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
          }
          Homestead homestead = new Homestead(s);
          homestead.raider(x - 2.9, y, z + 1.4, 90, "iron", "iron_axe");
          homestead.raider(x - 2.4, y, z - 0.9, 90, "chainmail", "iron_axe");
        });
    run("kill @e[type=item]", "kill @e[type=arrow]");
    view("22-raid", time, x - 5.5, y + 2.6, z + 8.5, x - 5.5, y + 1.7, z);
    run("mineheim raid stop", "kill @e[tag=raider]");
    server.runOnServer(s -> new Homestead(s).raiders());
  }

  void killWave() {
    server.runOnServer(s -> halted(s.overworld()).forEach(mob -> mob.kill(s.overworld())));
  }

  /** The raiders, made to stand still, the banner bearer first. Nothing else hostile spawns. */
  private static List<Mob> halted(ServerLevel level) {
    AABB yard = AABB.ofSize(new Vec3(Homestead.WEST, Homestead.FLOOR, Homestead.RIDGE), 120, 80, 120);
    List<Mob> raiders =
        new ArrayList<>(
            level.getEntitiesOfClass(Mob.class, yard, mob -> mob instanceof Enemy && mob.isAlive()));
    raiders.forEach(mob -> mob.setNoAi(true));
    raiders.sort(
        Comparator.comparing(mob -> !mob.getItemBySlot(EquipmentSlot.HEAD).is(ItemTags.BANNERS)));
    return raiders;
  }

  /**
   * The Meadows altar the world grows nearest the homestead, with the trees around it felled, then
   * Skovhorn called up beside its stone.
   */
  private void altar() {
    BlockPos stone = clearAltar();
    Direction skull = skullOf(stone);
    Vec3 middle = Vec3.atBottomCenterOf(stone);
    Vec3 front = skull.getOpposite().getUnitVec3();
    Vec3 side = skull.getClockWise().getUnitVec3();
    Vec3 eye = middle.add(front.scale(13)).add(side.scale(4));
    view("21-altar", 12300, eye.x, eye.y + 4, eye.z, middle.x, middle.y + 3.2, middle.z);

    // Beside the way the player looks, whose back would hide it.
    Vec3 stag = middle.add(front.scale(4.5)).add(side.scale(-2.5));
    Vec3 stand = middle.add(front.scale(9)).add(side.scale(1.5));
    Vec3 way = stand.subtract(stag);
    run(
        "gamemode survival @a",
        "clear @a",
        "summon mineheim_wilds:skovhorn %s %s %s {NoAI:1b,PersistenceRequired:1b,Rotation:[%sf,0f]}"
            .formatted(
                stag.x,
                top((int) Math.floor(stag.x), (int) Math.floor(stag.z)) + 1,
                stag.z,
                Math.toDegrees(Math.atan2(way.z, way.x)) - 90),
        look(
            stand.x,
            top((int) Math.floor(stand.x), (int) Math.floor(stand.z)) + 1,
            stand.z,
            middle.x,
            middle.y,
            middle.z));
    dress();
    run("item replace entity @a hotbar.0 with iron_axe", "item replace entity @a hotbar.1 with bow");
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    context.runOnClient(mc -> mc.options.fov().set(60));
    drawn();
    shot("20-skovhorn", true);
    camera(CameraType.FIRST_PERSON);
    run("kill @e[type=mineheim_wilds:skovhorn]");
  }

  /** Goes to the Meadows altar nearest the homestead, fells the trees around it and finds its stone. */
  BlockPos clearAltar() {
    BlockPos altar =
        server.computeOnServer(
            s -> nearestAltar(s.overworld(), "mineheim_wilds:meadows_altar"));
    run("gamemode spectator @a", tp(altar.getX(), altar.getY() + 20, altar.getZ()));
    settle(40);
    BlockPos stone = server.computeOnServer(s -> offeringStone(s.overworld(), altar));
    // In quarters, under the command's block limit.
    for (int quarter = 0; quarter < 4; quarter++) {
      fell(stone.offset(quarter % 2 * 24 - 12, -2, quarter / 2 * 24 - 12), 12);
    }
    return stone;
  }

  Direction skullOf(BlockPos stone) {
    return server.computeOnServer(s -> skull(s.overworld(), stone));
  }

  /** Two of the crew beside whoever stands before the longhouse door. */
  void crew(double x, int y, double z) {
    server.runOnServer(
        s -> {
          Homestead homestead = new Homestead(s);
          homestead.raider(x - 0.3, y, z + 1.6, 90, "iron", "iron_axe");
          homestead.raider(x - 0.2, y, z - 1.7, 90, "chainmail", "iron_axe");
        });
  }

  List<Homestead.Placed> takeDown() {
    return server.computeOnServer(s -> new Homestead(s).takeDown());
  }

  void put(List<Homestead.Placed> blocks) {
    server.runOnServer(s -> new Homestead(s).put(blocks));
  }

  /** Where the altar of a kind nearest the homestead grows. */
  static BlockPos nearestAltar(ServerLevel level, String structure) {
    var altar =
        level
            .registryAccess()
            .lookupOrThrow(Registries.STRUCTURE)
            .getOrThrow(
                ResourceKey.create(Registries.STRUCTURE, Identifier.parse(structure)));
    var found =
        level
            .getChunkSource()
            .getGenerator()
            .findNearestMapStructure(
                level, HolderSet.direct(altar), new BlockPos(2950, 70, 1800), 100, false);
    if (found == null) {
      throw new AssertionError("no " + structure + " near the homestead for seed " + SEED);
    }
    // The altar looks for level ground around the chunk it was found in, up to 64 blocks away.
    BlockPos centre =
        level
            .getChunk(found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4,
                ChunkStatus.STRUCTURE_STARTS)
            .getStartForStructure(altar.value())
            .getPieces()
            .getFirst()
            .getBoundingBox()
            .getCenter();
    System.out.println("altar at " + centre);
    return centre;
  }

  /** The offering stone of the altar round a spot. */
  static BlockPos offeringStone(ServerLevel level, BlockPos near) {
    int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, near.getX(), near.getZ());
    for (BlockPos pos : BlockPos.withinManhattan(near.atY(y), 24, 24, 24)) {
      if (level.getBlockState(pos).getBlock().getDescriptionId().endsWith(".offering_stone")) {
        return pos.immutable();
      }
    }
    throw new AssertionError("no altar was grown near " + near);
  }

  /** Which way from its offering stone a Meadows altar has its skull. */
  private static Direction skull(ServerLevel level, BlockPos stone) {
    for (Direction way : Direction.Plane.HORIZONTAL) {
      for (int up = 1; up < 6; up++) {
        if (level.getBlockState(stone.relative(way, 6).above(up)).is(Blocks.BONE_BLOCK)) {
          return way;
        }
      }
    }
    throw new AssertionError("no skull at the altar at " + stone);
  }

  /** Standing still and facing south, with the stars a wild one has to roll for. */
  private static String revenant(double x, int y, double z, int stars) {
    return "summon graveyard:revenant %s %d %s {NoAI:1b,PersistenceRequired:1b,Rotation:[0f,0f],"
            .formatted(x, y, z)
        + "\"fabric:attachments\":{\"mineheim_wilds:danger\":{tier:\"black_forest\",stars:%d}}}"
            .formatted(stars);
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
    double x = west - 6.5;
    double z = ridge + 1.5;
    int ground = standGround((int) Math.floor(x), (int) Math.floor(z));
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
        look(x, ground + 1, z, west + 0.5, Homestead.FLOOR + 2, ridge + 3.5));
    dress();
    select(0);
    camera(CameraType.THIRD_PERSON_BACK);
    shaders(true);
    context.runOnClient(mc -> mc.options.fov().set(70));
    drawn();
    run("thermoo temperature set @a -6000");
    // Frostiful's advancement toast covers the effect icons for a few seconds.
    settle(140);
    run("thermoo temperature set @a -6000");
    shot("8-cold", true);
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

  void shot(String name, boolean hud) {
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
    run(server, commands);
  }

  static void run(TestServerContext server, String... commands) {
    for (String command : commands) {
      server.runCommand(command);
    }
  }

  void select(int slot) {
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

  /**
   * A linked wooden portal on a low mossy dais, facing west, with barrels beside it for the metal. Its
   * partner stands in the woods behind it, out of the frame.
   */
  private void buildPortal(BlockPos at) {
    int x = at.getX();
    int y = at.getY();
    int z = at.getZ();
    run(
        f(x - 3, y + 1, z - 3, x + 2, y + 8, z + 3, "air"),
        f(x - 3, y - 3, z - 3, x + 2, y, z + 3, "cobblestone"),
        f(x - 3, y + 1, z - 3, x + 2, y + 1, z + 3, "stone_bricks"),
        s(x - 3, y + 1, z - 2, "mossy_stone_bricks"),
        s(x - 2, y + 1, z + 1, "mossy_stone_bricks"),
        s(x - 1, y + 1, z - 1, "cracked_stone_bricks"),
        s(x - 3, y + 1, z + 3, "mossy_stone_bricks"),
        f(x - 4, y + 1, z - 1, x - 4, y + 1, z + 1, "stone_brick_stairs[facing=east]"),
        f(x, y + 2, z - 3, x, y + 3, z - 3, "mossy_stone_brick_wall"),
        s(x, y + 4, z - 3, "lantern"),
        f(x, y + 2, z + 3, x, y + 3, z + 3, "mossy_stone_brick_wall"),
        s(x, y + 4, z + 3, "lantern"),
        s(x - 1, y + 2, z + 3, "barrel[facing=west]"),
        s(x - 1, y + 2, z - 3, "barrel[facing=up]"));
    woodenPortal(x, y + 2, z, "Stones");
    woodenPortal(x + 40, top(x + 40, z) + 1, z, "Stones");
  }

  /** A whole wooden portal facing west, its middle column's foot at the position. */
  private void woodenPortal(int x, int y, int z, String name) {
    String[] columns = {"left", "middle", "right"};
    for (int column = 0; column < columns.length; column++) {
      for (int row = 0; row < 3; row++) {
        String foot = column == 1 && row == 0 ? "{name:\"" + name + "\"}" : "";
        run(
            s(x, y + row, z - 1 + column, "mineheim_portals:wooden_portal[facing=west,column="
                + columns[column] + ",row=" + row + "]" + foot + " strict"));
      }
    }
  }

  private static String f(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
    return "fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + block;
  }

  private static String s(int x, int y, int z, String block) {
    return "setblock " + x + " " + y + " " + z + " " + block;
  }
}
