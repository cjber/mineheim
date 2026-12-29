package dev.cjber.mineheim.capture;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Creates fresh worlds with the pack's default settings and measures whether a new player's opening
 * hours work: spawn safety and load time, walking distances to opening needs on the same land,
 * reachability of the nearest Meadows altar via the carved rune's search, and surviving the first
 * night in the open.
 */
@SuppressWarnings("UnstableApiUsage")
final class Start {
  private static final int MAX_WALK = 400;
  private static final int MAX_SWIM = 8;
  private static final int GRID_SIZE = MAX_WALK * 2 + 1;
  private static final int UNFOUND = Integer.MAX_VALUE;
  private static final int OPENING_LIMIT = 200;
  private static final int CROSSING_LIMIT = 400;
  private static final int ALTAR_RADIUS = 7;

  private static final int COARSE_STEP = 16;
  private static final int COARSE_SUBSTEP = 4;
  private static final int COARSE_MARGIN = 512;
  private static final int MAX_COARSE_CELLS = 8192;

  private static final int DAY = 24000;
  private static final int DUSK = 12000;
  private static final int DAWN = 23500;
  private static final int MAX_NIGHT_TICKS = 12000;
  private static final double FIGHT_RANGE = 16.0;

  private static final TagKey<Biome> MEADOWS_BIOMES =
      TagKey.create(Registries.BIOME, Identifier.parse("mineheim_wilds:tier/meadows"));
  private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

  private static boolean damageListenerRegistered;
  private static volatile NightTracker activeNight;

  private final Captures captures;
  private final ClientGameTestContext context;
  private final TestInput input;

  Start(Captures captures, ClientGameTestContext context) {
    this.captures = captures;
    this.context = context;
    this.input = context.getInput();
  }

  /** Tests the given comma-separated seeds, or seeds 1..PLAYTEST_ROUNDS when empty. */
  void run(String spec) {
    ensureDamageListener();
    List<String> seeds =
        spec.isEmpty()
            ? IntStream.rangeClosed(1, Playtest.playtestRounds())
                .mapToObj(Integer::toString)
                .toList()
            : Arrays.stream(spec.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    if (seeds.isEmpty()) {
      throw new AssertionError("no seeds given for start playtest");
    }
    input.resizeWindow(Captures.FAST_WIDTH, Captures.FAST_HEIGHT);
    List<WorldReport> reports = new ArrayList<>();
    List<String> failures = new ArrayList<>();
    for (String seed : seeds) {
      WorldReport report = measureSeed(seed);
      reports.add(report);
      printWorld(report);
      collectFailures(report, failures);
    }
    printSummary(reports);
    if (!failures.isEmpty()) {
      throw new AssertionError(String.join("; ", failures));
    }
  }

  private static void ensureDamageListener() {
    if (damageListenerRegistered) {
      return;
    }
    damageListenerRegistered = true;
    ServerLivingEntityEvents.AFTER_DAMAGE.register(
        (entity, source, baseDamageTaken, damageTaken, blocked) -> {
          NightTracker tracker = activeNight;
          if (tracker != null && entity instanceof ServerPlayer && damageTaken > 0) {
            tracker.record(source, damageTaken);
          }
        });
  }

  private WorldReport measureSeed(String seed) {
    int defaultRenderDistance =
        context.computeOnClient(mc -> mc.options.renderDistance().get());
    long started = System.nanoTime();
    try (TestSingleplayerContext world =
        context
            .worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(
                settings -> {
                  settings.setName("start-" + seed);
                  settings.setSeed(seed);
                })
            .create()) {
      TestServerContext server = world.getServer();
      for (int tick = 0; tick < 400; tick++) {
        boolean loaded =
            server.computeOnServer(
                s ->
                    !s.getPlayerList().getPlayers().isEmpty()
                        && s.getPlayerList().getPlayers().getFirst().connection.hasClientLoaded());
        if (loaded) {
          break;
        }
        context.waitTick();
      }
      double loadSeconds = (System.nanoTime() - started) / 1e9;
      // Give the spawned player a moment to land if they appeared slightly above ground or water.
      for (int tick = 0; tick < 40; tick++) {
        boolean settled =
            server.computeOnServer(
                s -> {
                  ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
                  return player.onGround() || player.isInWater();
                });
        if (settled) {
          break;
        }
        context.waitTick();
      }
      try {
        SpawnReport spawn =
            server.computeOnServer(s -> measureSpawn(s.overworld(), player(s), loadSeconds));
        // Reduce render distance after measuring load time so chunk meshing stays cheap.
        setRenderDistance(6);
        Optional<BlockPos> altar = findMeadowsAltar(server, spawn.pos());
        LandReport land =
            server.computeOnServer(
                s -> measureLand(s.overworld(), spawn.pos(), altar.orElse(null)));
        NightReport night = firstNight(server, spawn.pos());
        return new WorldReport(seed, spawn, land, night);
      } finally {
        releaseMovement();
        activeNight = null;
        setRenderDistance(defaultRenderDistance);
      }
    }
  }

  private void setRenderDistance(int distance) {
    context.runOnClient(
        mc -> {
          mc.options.renderDistance().set(distance);
          mc.options.broadcastOptions();
        });
  }

  private static ServerPlayer player(MinecraftServer server) {
    return server.getPlayerList().getPlayers().getFirst();
  }

  private static SpawnReport measureSpawn(
      ServerLevel level, ServerPlayer player, double loadSeconds) {
    BlockPos feet = player.blockPosition();
    boolean inWater =
        player.isInWater()
            || !level.getFluidState(feet).isEmpty()
            || !level.getFluidState(feet.below()).isEmpty();
    boolean onLand =
        !inWater
            && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
    Holder<Biome> biome = level.getBiome(feet);
    boolean meadows = biome.is(MEADOWS_BIOMES);
    String biomeName = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown");
    boolean inTree =
        isTree(level.getBlockState(feet.below()))
            || isTree(level.getBlockState(feet))
            || isTree(level.getBlockState(feet.above()));
    int light =
        Math.max(
            level.getBrightness(LightLayer.SKY, feet),
            level.getBrightness(LightLayer.BLOCK, feet));
    boolean inDark = light < 8;
    return new SpawnReport(
        feet, biomeName, onLand, meadows, inWater, inTree, inDark, loadSeconds);
  }

  private static boolean isTree(BlockState state) {
    return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
  }

  /** Uses mineheim_wilds's AltarSearch directly; waits on the gametest thread so TickTasks run. */
  private Optional<BlockPos> findMeadowsAltar(TestServerContext server, BlockPos from) {
    PendingAltarSearch pending =
        server.computeOnServer(s -> startAltarSearch(s.overworld(), from));
    for (int tick = 0; tick < 2400 && !pending.future().isDone(); tick++) {
      context.waitTick();
    }
    if (!pending.future().isDone()) {
      pending.stop().run();
      return Optional.empty();
    }
    return pending.future().join();
  }

  private record PendingAltarSearch(CompletableFuture<Optional<BlockPos>> future, Runnable stop) {}

  @SuppressWarnings("unchecked")
  private static PendingAltarSearch startAltarSearch(ServerLevel level, BlockPos from) {
    try {
      Class<?> tierType = Class.forName("dev.cjber.mineheimwilds.Tier");
      Object meadows = tierType.getMethod("valueOf", String.class).invoke(null, "MEADOWS");
      Class<?> searchType = Class.forName("dev.cjber.mineheimwilds.journey.AltarSearch");
      Constructor<?> ctor =
          searchType.getDeclaredConstructor(ServerLevel.class, tierType, BlockPos.class);
      ctor.setAccessible(true);
      Object search = ctor.newInstance(level, meadows, from);
      Method run = searchType.getDeclaredMethod("run");
      run.setAccessible(true);
      Method stop = searchType.getDeclaredMethod("stop");
      stop.setAccessible(true);
      CompletableFuture<Optional<BlockPos>> future =
          (CompletableFuture<Optional<BlockPos>>) run.invoke(search);
      return new PendingAltarSearch(
          future,
          () -> {
            try {
              stop.invoke(search);
            } catch (ReflectiveOperationException ignored) {
              // Best-effort cancellation on timeout.
            }
          });
    } catch (ReflectiveOperationException changed) {
      throw new IllegalStateException(changed);
    }
  }

  private static LandReport measureLand(ServerLevel level, BlockPos spawn, BlockPos altar) {
    int spawnX = spawn.getX();
    int spawnZ = spawn.getZ();
    ChunkCache chunks = new ChunkCache(level, spawnX, spawnZ);
    int[] minDist = new int[GRID_SIZE * GRID_SIZE];
    Arrays.fill(minDist, UNFOUND);
    byte[] bestSwim = new byte[GRID_SIZE * GRID_SIZE];
    Arrays.fill(bestSwim, (byte) (MAX_SWIM + 1));

    BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    LevelChunk startChunk = chunks.get(spawnX, spawnZ);
    int startY =
        startChunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawnX & 15, spawnZ & 15);
    // If spawn landed on a tree trunk, start the surface walk on the ground beneath it.
    while (startY > level.getMinY()
        && startChunk.getBlockState(pos.set(spawnX, startY, spawnZ)).is(BlockTags.LOGS)) {
      startY--;
    }
    FluidState startFluid = startChunk.getFluidState(spawnX, startY, spawnZ);
    int startSwim = !startFluid.isEmpty() && startFluid.is(FluidTags.WATER) ? 1 : 0;

    int startIdx = MAX_WALK * GRID_SIZE + MAX_WALK;
    minDist[startIdx] = 0;
    bestSwim[startIdx] = (byte) startSwim;

    long[] queue = new long[131_072];
    int head = 0;
    int tail = 0;
    queue[tail++] = packNode(startIdx, 0, startSwim, startY);

    int logDist = UNFOUND;
    int stoneDist = UNFOUND;
    int coalDist = UNFOUND;
    int gravelDist = UNFOUND;
    int woolDist = UNFOUND;
    int maxY = level.getMaxY();

    while (head < tail) {
      long node = queue[head++];
      int idx = (int) (node & 0xFFFFFL);
      int dist = (int) ((node >>> 20) & 0x1FFL);
      int swim = (int) ((node >>> 29) & 0xFL);
      int curY = (int) ((node >>> 33) & 0x3FFL) - 256;
      if (swim > bestSwim[idx]) {
        continue;
      }

      int dx = idx / GRID_SIZE - MAX_WALK;
      int dz = idx % GRID_SIZE - MAX_WALK;
      int x = spawnX + dx;
      int z = spawnZ + dz;
      LevelChunk chunk = chunks.get(x, z);
      boolean dry = swim == 0;

      if (dry) {
        BlockState ground = chunk.getBlockState(pos.set(x, curY, z));
        if (logDist == UNFOUND && ground.is(BlockTags.LOGS)) {
          logDist = dist;
        }
        if (stoneDist == UNFOUND && isStone(ground)) {
          stoneDist = dist;
        }
        if (gravelDist == UNFOUND && ground.is(Blocks.GRAVEL)) {
          gravelDist = dist;
        }
        if (woolDist == UNFOUND && ground.is(BlockTags.WOOL)) {
          woolDist = dist;
        }
        if (coalDist == UNFOUND && chunks.hasCoalInColumn(chunk, x, z, curY)) {
          coalDist = dist;
        }
      } else if (gravelDist == UNFOUND) {
        int floorY = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
        if (curY - floorY <= 4 && chunk.getBlockState(pos.set(x, floorY, z)).is(Blocks.GRAVEL)) {
          gravelDist = dist;
        }
      }

      boolean needBlocks =
          dry
              && (logDist == UNFOUND
                  || stoneDist == UNFOUND
                  || gravelDist == UNFOUND
                  || woolDist == UNFOUND);
      for (int[] dir : DIRS) {
        int ndx = dx + dir[0];
        int ndz = dz + dir[1];
        int nx = spawnX + ndx;
        int nz = spawnZ + ndz;
        LevelChunk nChunk = chunks.get(nx, nz);
        int nTopY = nChunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, nx & 15, nz & 15);

        if (needBlocks) {
          int wallTop = Math.min(maxY, curY + 3);
          for (int y = curY; y <= wallTop; y++) {
            BlockState state = nChunk.getBlockState(pos.set(nx, y, nz));
            if (logDist == UNFOUND && state.is(BlockTags.LOGS)) {
              logDist = dist;
            }
            if (stoneDist == UNFOUND && isStone(state)) {
              stoneDist = dist;
            }
            if (gravelDist == UNFOUND && state.is(Blocks.GRAVEL)) {
              gravelDist = dist;
            }
            if (woolDist == UNFOUND && state.is(BlockTags.WOOL)) {
              woolDist = dist;
            }
          }
          // Catch exposed stone or gravel on the floor of a shallow cave mouth or pit beside us.
          if (nTopY < curY
              && curY - nTopY <= 6
              && nChunk.getFluidState(nx, nTopY, nz).isEmpty()) {
            BlockState pit = nChunk.getBlockState(pos.set(nx, nTopY, nz));
            if (stoneDist == UNFOUND && isStone(pit)) {
              stoneDist = dist;
            }
            if (gravelDist == UNFOUND && pit.is(Blocks.GRAVEL)) {
              gravelDist = dist;
            }
          }
        }

        if (dist >= MAX_WALK || Math.abs(ndx) > MAX_WALK || Math.abs(ndz) > MAX_WALK) {
          continue;
        }
        if (nTopY > curY + 1 || nTopY < curY - 3) {
          continue;
        }
        FluidState nFluid = nChunk.getFluidState(nx, nTopY, nz);
        int nSwim;
        if (nFluid.isEmpty()) {
          nSwim = 0;
        } else if (nFluid.is(FluidTags.WATER)) {
          nSwim = swim + 1;
          if (nSwim > MAX_SWIM) {
            continue;
          }
        } else {
          continue;
        }

        int nIdx = (ndx + MAX_WALK) * GRID_SIZE + (ndz + MAX_WALK);
        if (nSwim < bestSwim[nIdx]) {
          bestSwim[nIdx] = (byte) nSwim;
          if (minDist[nIdx] == UNFOUND) {
            minDist[nIdx] = dist + 1;
          }
          if (tail == queue.length) {
            queue = Arrays.copyOf(queue, queue.length * 2);
          }
          queue[tail++] = packNode(nIdx, dist + 1, nSwim, nTopY);
        }
      }
    }

    // Flush queued chunk status transitions so entities in newly loaded chunks are visible.
    while (level.getChunkSource().pollTask()) {}

    int foodDist = UNFOUND;
    List<LeatherSource> leatherSources = new ArrayList<>();
    for (Entity entity : level.getAllEntities()) {
      if (!entity.isAlive()) {
        continue;
      }
      BlockPos ep = entity.blockPosition();
      int d = nearestVisited(minDist, spawnX, spawnZ, ep.getX(), ep.getZ());
      if (d == UNFOUND) {
        continue;
      }
      EntityType<?> type = entity.getType();
      if (isFoodAnimal(type)) {
        foodDist = Math.min(foodDist, d);
      }
      if (type == EntityType.SHEEP) {
        woolDist = Math.min(woolDist, d);
      }
      int eighths = leatherEighths(type);
      if (eighths > 0) {
        leatherSources.add(new LeatherSource(d, eighths));
      }
    }
    leatherSources.sort(Comparator.comparingInt(LeatherSource::dist));
    int leather8Dist = UNFOUND;
    int accumulated = 0;
    for (LeatherSource source : leatherSources) {
      accumulated += source.eighths();
      if (accumulated >= 64) {
        leather8Dist = source.dist();
        break;
      }
    }

    AltarReport altarReport = measureAltar(level, spawn, altar, minDist);
    return new LandReport(
        logDist, stoneDist, coalDist, foodDist, leather8Dist, gravelDist, woolDist, altarReport);
  }

  private static long packNode(int idx, int dist, int swim, int y) {
    return (idx & 0xFFFFFL)
        | ((dist & 0x1FFL) << 20)
        | ((swim & 0xFL) << 29)
        | (((y + 256L) & 0x3FFL) << 33);
  }

  private static boolean isStone(BlockState state) {
    return state.is(Blocks.STONE)
        || state.is(Blocks.COBBLESTONE)
        || state.is(Blocks.MOSSY_COBBLESTONE)
        || state.is(Blocks.DEEPSLATE)
        || state.is(Blocks.COBBLED_DEEPSLATE);
  }

  private static boolean isFoodAnimal(EntityType<?> type) {
    return type == EntityType.COW
        || type == EntityType.MOOSHROOM
        || type == EntityType.PIG
        || type == EntityType.SHEEP
        || type == EntityType.CHICKEN
        || type == EntityType.RABBIT;
  }

  /** Expected leather drop in eighths of a leather (1.0 for cows/equines, 0.125 for rabbits). */
  private static int leatherEighths(EntityType<?> type) {
    if (type == EntityType.COW
        || type == EntityType.MOOSHROOM
        || type == EntityType.HORSE
        || type == EntityType.DONKEY
        || type == EntityType.MULE
        || type == EntityType.LLAMA
        || type == EntityType.TRADER_LLAMA) {
      return 8;
    }
    if (type == EntityType.RABBIT) {
      return 1;
    }
    return 0;
  }

  private static int nearestVisited(int[] minDist, int spawnX, int spawnZ, int x, int z) {
    int best = gridDist(minDist, spawnX, spawnZ, x, z);
    for (int[] dir : DIRS) {
      best = Math.min(best, gridDist(minDist, spawnX, spawnZ, x + dir[0], z + dir[1]));
    }
    return best;
  }

  private static int gridDist(int[] minDist, int spawnX, int spawnZ, int x, int z) {
    int dx = x - spawnX;
    int dz = z - spawnZ;
    if (Math.abs(dx) > MAX_WALK || Math.abs(dz) > MAX_WALK) {
      return UNFOUND;
    }
    return minDist[(dx + MAX_WALK) * GRID_SIZE + (dz + MAX_WALK)];
  }

  private static AltarReport measureAltar(
      ServerLevel level, BlockPos spawn, BlockPos altar, int[] minDist) {
    if (altar == null) {
      return new AltarReport(false, UNFOUND, false, UNFOUND);
    }
    int walk = UNFOUND;
    for (int ox = -ALTAR_RADIUS; ox <= ALTAR_RADIUS; ox++) {
      for (int oz = -ALTAR_RADIUS; oz <= ALTAR_RADIUS; oz++) {
        if (ox * ox + oz * oz <= ALTAR_RADIUS * ALTAR_RADIUS) {
          walk =
              Math.min(
                  walk,
                  gridDist(
                      minDist, spawn.getX(), spawn.getZ(), altar.getX() + ox, altar.getZ() + oz));
        }
      }
    }
    if (walk != UNFOUND) {
      return new AltarReport(true, walk, true, 0);
    }

    int straight =
        (int) Math.round(Math.hypot(altar.getX() - spawn.getX(), altar.getZ() - spawn.getZ()));
    CoarseSea sea = new CoarseSea(level, spawn, altar);
    IslandFill spawnIsland = sea.floodFill(spawn.getX(), spawn.getZ());
    long altarCell = sea.cellKey(altar.getX(), altar.getZ());
    if (spawnIsland.cells().contains(altarCell)) {
      return new AltarReport(true, straight, true, 0);
    }

    int crossing = sea.longestWaterRun(spawn.getX(), spawn.getZ(), altar.getX(), altar.getZ());
    if (!spawnIsland.capped() && !spawnIsland.coast().isEmpty()) {
      IslandFill altarIsland = sea.floodFill(altar.getX(), altar.getZ());
      if (!altarIsland.capped() && !altarIsland.coast().isEmpty()) {
        long bestDistSq = Long.MAX_VALUE;
        int bestSx = spawn.getX();
        int bestSz = spawn.getZ();
        int bestAx = altar.getX();
        int bestAz = altar.getZ();
        for (int[] sc : spawnIsland.coast()) {
          for (int[] ac : altarIsland.coast()) {
            long ddx = sc[0] - ac[0];
            long ddz = sc[1] - ac[1];
            long d2 = ddx * ddx + ddz * ddz;
            if (d2 < bestDistSq) {
              bestDistSq = d2;
              bestSx = sc[0];
              bestSz = sc[1];
              bestAx = ac[0];
              bestAz = ac[1];
            }
          }
        }
        crossing = Math.min(crossing, sea.longestWaterRun(bestSx, bestSz, bestAx, bestAz));
      }
    }
    return new AltarReport(true, straight, false, crossing);
  }

  private NightReport firstNight(TestServerContext server, BlockPos spawn) {
    Captures.run(
        server,
        "gamerule immediate_respawn true",
        "gamerule keep_inventory true",
        "gamerule send_command_feedback false",
        "gamerule show_advancement_messages false",
        "gamerule show_death_messages false",
        "clear @a",
        "effect clear @a",
        "effect give @a instant_health 1 10 true",
        "thermoo temperature set @a 0",
        "item replace entity @a armor.head with leather_helmet",
        "item replace entity @a armor.chest with leather_chestplate",
        "item replace entity @a armor.legs with leather_leggings",
        "item replace entity @a armor.feet with leather_boots",
        "item replace entity @a hotbar.0 with stone_sword",
        "item replace entity @a hotbar.1 with cooked_beef 2",
        "item replace entity @a hotbar.2 with cooked_porkchop 2",
        "item replace entity @a hotbar.3 with cooked_mutton 2",
        "item replace entity @a hotbar.4 with cooked_chicken 2");
    context.runOnClient(mc -> mc.player.setXRot(0));
    context.waitTicks(10);
    for (int slot = 1; slot <= 4; slot++) {
      captures.select(slot);
      input.holdMouseFor(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 45);
      context.waitTicks(10);
    }
    captures.select(0);
    Captures.run(
        server,
        "effect give @a instant_health 1 10 true",
        "thermoo temperature set @a 0",
        "time set " + DUSK);
    context.waitTicks(5);

    int startDeaths =
        server.computeOnServer(
            s -> player(s).getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)));
    NightTracker tracker = new NightTracker();
    activeNight = tracker;
    Vec3 spawnCenter = Vec3.atBottomCenterOf(spawn);
    float coldest = Float.MAX_VALUE;
    boolean raidCame = false;
    int lastDeaths = startDeaths;

    try {
      for (int tick = 0; tick < MAX_NIGHT_TICKS; tick++) {
        NightTick snap =
            server.computeOnServer(
                s -> {
                  ServerPlayer p = player(s);
                  return new NightTick(
                      Math.floorMod(s.overworld().getOverworldClockTime(), DAY),
                      p.isAlive(),
                      Systems.warmth(p),
                      !Systems.active(s).isEmpty(),
                      p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)),
                      Systems.nearestHostile(p, FIGHT_RANGE));
                });
        coldest = Math.min(coldest, snap.warmth());
        raidCame |= snap.raid();
        lastDeaths = snap.deaths();
        if (snap.time() < DUSK || snap.time() >= DAWN) {
          break;
        }
        if (!snap.alive()) {
          releaseMovement();
          context.waitTick();
          continue;
        }
        if (snap.foe() == null) {
          holdKey(GLFW.GLFW_KEY_W, false);
          holdKey(GLFW.GLFW_KEY_S, false);
          holdKey(GLFW.GLFW_KEY_SPACE, context.computeOnClient(mc -> mc.player.isInWater()));
        } else {
          Systems.face(context, snap.foe().at());
          double dist = snap.foe().me().distanceTo(snap.foe().at());
          double fromSpawn = snap.foe().me().subtract(spawnCenter).horizontalDistance();
          float ready = context.computeOnClient(mc -> mc.player.getAttackStrengthScale(0));
          holdKey(GLFW.GLFW_KEY_W, dist > 2.5 && fromSpawn < FIGHT_RANGE);
          holdKey(GLFW.GLFW_KEY_S, dist < 2.2 && ready < 0.7F);
          holdKey(
              GLFW.GLFW_KEY_SPACE,
              context.computeOnClient(
                  mc -> mc.player.isInWater() || mc.player.horizontalCollision));
          if (ready >= 0.95F
              && context.computeOnClient(
                  mc ->
                      mc.hitResult instanceof EntityHitResult hit
                          && hit.getEntity() instanceof LivingEntity)) {
            input.pressKey(options -> options.keyAttack);
          }
        }
        context.waitTick();
      }
    } finally {
      releaseMovement();
      activeNight = null;
    }
    return new NightReport(
        tracker.snapshot(),
        lastDeaths - startDeaths,
        coldest == Float.MAX_VALUE ? 0.0F : coldest,
        raidCame);
  }

  private void holdKey(int key, boolean down) {
    if (down) {
      input.holdKey(key);
    } else {
      input.releaseKey(key);
    }
  }

  private void releaseMovement() {
    input.releaseKey(GLFW.GLFW_KEY_W);
    input.releaseKey(GLFW.GLFW_KEY_S);
    input.releaseKey(GLFW.GLFW_KEY_SPACE);
  }

  private static void collectFailures(WorldReport report, List<String> failures) {
    String prefix = "seed " + report.seed() + ": ";
    if (report.spawn().inWater()) {
      failures.add(prefix + "spawned in water");
    }
    if (report.land().logDist() > OPENING_LIMIT) {
      failures.add(prefix + "no log within 200 blocks (" + fmtWalk(report.land().logDist()) + ")");
    }
    if (report.land().foodDist() > OPENING_LIMIT) {
      failures.add(
          prefix + "no food animal within 200 blocks (" + fmtWalk(report.land().foodDist()) + ")");
    }
    if (report.land().stoneDist() > OPENING_LIMIT) {
      failures.add(
          prefix + "no stone within 200 blocks (" + fmtWalk(report.land().stoneDist()) + ")");
    }
    AltarReport altar = report.land().altar();
    if (!altar.found() || (!altar.sameLand() && altar.crossing() >= CROSSING_LIMIT)) {
      failures.add(
          prefix
              + "no altar reachable by land or crossing under 400 blocks (found="
              + altar.found()
              + ", sameLand="
              + altar.sameLand()
              + ", crossing="
              + fmtAltar(altar.crossing())
              + ")");
    }
    if (report.night().raidCame()) {
      failures.add(prefix + "a raid came before a boss was beaten");
    }
  }

  private static void printWorld(WorldReport report) {
    SpawnReport s = report.spawn();
    LandReport l = report.land();
    AltarReport a = l.altar();
    NightReport n = report.night();
    System.out.println(
        String.format(
            Locale.ROOT,
            "PLAYTEST start seed %s: load %.1fs, spawn %s (land=%s, meadows=%s, water=%s, tree=%s,"
                + " dark=%s); walk log=%s, stone=%s, coal=%s, food=%s, leather8=%s, gravel=%s,"
                + " wool=%s; altar dist=%s, sameLand=%s, crossing=%s; night dmg=%s, deaths=%d,"
                + " coldest=%.2f, raid=%s",
            report.seed(),
            s.loadSeconds(),
            s.biome(),
            s.onLand(),
            s.meadows(),
            s.inWater(),
            s.inTree(),
            s.inDark(),
            fmtWalk(l.logDist()),
            fmtWalk(l.stoneDist()),
            fmtWalk(l.coalDist()),
            fmtWalk(l.foodDist()),
            fmtWalk(l.leather8Dist()),
            fmtWalk(l.gravelDist()),
            fmtWalk(l.woolDist()),
            fmtAltar(a.distance()),
            a.sameLand(),
            fmtAltar(a.crossing()),
            fmtDamage(n.damageBySource()),
            n.deaths(),
            n.coldest(),
            n.raidCame()));
  }

  private static void printSummary(List<WorldReport> reports) {
    System.out.println(
        String.format(
            Locale.ROOT,
            "PLAYTEST start summary (%d seeds): log %s, stone %s, coal %s, food %s, leather8 %s,"
                + " gravel %s, wool %s, altar %s, crossing %s",
            reports.size(),
            summaryWalk(reports.stream().mapToInt(r -> r.land().logDist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().stoneDist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().coalDist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().foodDist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().leather8Dist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().gravelDist()).toArray()),
            summaryWalk(reports.stream().mapToInt(r -> r.land().woolDist()).toArray()),
            summaryAltar(reports.stream().mapToInt(r -> r.land().altar().distance()).toArray()),
            summaryAltar(reports.stream().mapToInt(r -> r.land().altar().crossing()).toArray())));
  }

  private static String summaryWalk(int[] values) {
    Arrays.sort(values);
    return "med=" + fmtWalk(median(values)) + " max=" + fmtWalk(values[values.length - 1]);
  }

  private static String summaryAltar(int[] values) {
    Arrays.sort(values);
    return "med=" + fmtAltar(median(values)) + " max=" + fmtAltar(values[values.length - 1]);
  }

  private static int median(int[] sorted) {
    int n = sorted.length;
    if (n % 2 == 1) {
      return sorted[n / 2];
    }
    int a = sorted[n / 2 - 1];
    int b = sorted[n / 2];
    return a == UNFOUND || b == UNFOUND ? UNFOUND : (a + b) / 2;
  }

  private static String fmtWalk(int distance) {
    return distance == UNFOUND ? ">" + MAX_WALK : Integer.toString(distance);
  }

  private static String fmtAltar(int distance) {
    return distance == UNFOUND ? "none" : Integer.toString(distance);
  }

  private static String fmtDamage(Map<String, Double> damage) {
    if (damage.isEmpty()) {
      return "none";
    }
    List<String> parts = new ArrayList<>();
    damage.forEach(
        (source, amount) -> parts.add(String.format(Locale.ROOT, "%s=%.1f", source, amount)));
    return String.join("+", parts);
  }

  private record SpawnReport(
      BlockPos pos,
      String biome,
      boolean onLand,
      boolean meadows,
      boolean inWater,
      boolean inTree,
      boolean inDark,
      double loadSeconds) {}

  private record AltarReport(boolean found, int distance, boolean sameLand, int crossing) {}

  private record LandReport(
      int logDist,
      int stoneDist,
      int coalDist,
      int foodDist,
      int leather8Dist,
      int gravelDist,
      int woolDist,
      AltarReport altar) {}

  private record NightReport(
      Map<String, Double> damageBySource, int deaths, float coldest, boolean raidCame) {}

  private record WorldReport(
      String seed, SpawnReport spawn, LandReport land, NightReport night) {}

  private record LeatherSource(int dist, int eighths) {}

  private record NightTick(
      long time, boolean alive, float warmth, boolean raid, int deaths, Systems.Raider foe) {}

  private static final class NightTracker {
    private final Map<String, Double> damage = new TreeMap<>();

    synchronized void record(DamageSource source, float amount) {
      String key =
          source.getEntity() != null
              ? EntityType.getKey(source.getEntity().getType()).getPath()
              : source.getMsgId();
      damage.merge(key, (double) amount, Double::sum);
    }

    synchronized Map<String, Double> snapshot() {
      return new TreeMap<>(damage);
    }
  }

  /** Caches loaded chunks and section-level coal palette checks for one 400-block BFS. */
  private static final class ChunkCache {
    private final ServerLevel level;
    private final int minChunkX;
    private final int minChunkZ;
    private final int depth;
    private final LevelChunk[] chunks;
    private final byte[] coalFlag;

    ChunkCache(ServerLevel level, int spawnX, int spawnZ) {
      this.level = level;
      this.minChunkX = (spawnX - MAX_WALK - 1) >> 4;
      int maxChunkX = (spawnX + MAX_WALK + 1) >> 4;
      this.minChunkZ = (spawnZ - MAX_WALK - 1) >> 4;
      int maxChunkZ = (spawnZ + MAX_WALK + 1) >> 4;
      this.depth = maxChunkZ - minChunkZ + 1;
      int total = (maxChunkX - minChunkX + 1) * depth;
      this.chunks = new LevelChunk[total];
      this.coalFlag = new byte[total];
    }

    LevelChunk get(int x, int z) {
      int ci = index(x, z);
      LevelChunk chunk = chunks[ci];
      if (chunk == null) {
        chunk = level.getChunk(x >> 4, z >> 4);
        chunks[ci] = chunk;
      }
      return chunk;
    }

    boolean hasCoalInColumn(LevelChunk chunk, int x, int z, int topY) {
      int ci = index(x, z);
      byte flag = coalFlag[ci];
      if (flag == 0) {
        flag = 1;
        LevelChunkSection[] sections = chunk.getSections();
        int minSec = chunk.getSectionIndex(Math.max(0, chunk.getMinY()));
        for (int s = Math.max(0, minSec); s < sections.length; s++) {
          LevelChunkSection section = sections[s];
          if (!section.hasOnlyAir() && section.maybeHas(st -> st.is(BlockTags.COAL_ORES))) {
            flag = 2;
            break;
          }
        }
        coalFlag[ci] = flag;
      }
      if (flag == 1) {
        return false;
      }
      int lx = x & 15;
      int lz = z & 15;
      int lowY = Math.max(0, chunk.getMinY());
      int highY = Math.min(chunk.getMaxY(), topY + 3);
      if (highY < lowY) {
        return false;
      }
      int startSec = chunk.getSectionIndex(lowY);
      int endSec = chunk.getSectionIndex(highY);
      for (int s = startSec; s <= endSec; s++) {
        LevelChunkSection section = chunk.getSection(s);
        if (section.hasOnlyAir() || !section.maybeHas(st -> st.is(BlockTags.COAL_ORES))) {
          continue;
        }
        int secY = chunk.getSectionYFromSectionIndex(s) << 4;
        int y0 = Math.max(lowY, secY);
        int y1 = Math.min(highY, secY + 15);
        for (int y = y0; y <= y1; y++) {
          if (section.getBlockState(lx, y & 15, lz).is(BlockTags.COAL_ORES)) {
            return true;
          }
        }
      }
      return false;
    }

    private int index(int x, int z) {
      return ((x >> 4) - minChunkX) * depth + ((z >> 4) - minChunkZ);
    }
  }

  private record IslandFill(Set<Long> cells, List<int[]> coast, boolean capped) {}

  /**
   * Checks whether an altar beyond the 400-block chunk BFS lies on the same island or across water,
   * using noise base heights so distant islands do not need to load chunks.
   */
  private static final class CoarseSea {
    private final ServerLevel level;
    private final ChunkGenerator generator;
    private final RandomState random;
    private final int seaLevel;
    private final int minX;
    private final int maxX;
    private final int minZ;
    private final int maxZ;
    private final Map<Long, Boolean> landCache = new HashMap<>();

    CoarseSea(ServerLevel level, BlockPos spawn, BlockPos altar) {
      this.level = level;
      this.generator = level.getChunkSource().getGenerator();
      this.random = level.getChunkSource().randomState();
      this.seaLevel = level.getSeaLevel();
      this.minX = Math.min(spawn.getX(), altar.getX()) - COARSE_MARGIN;
      this.maxX = Math.max(spawn.getX(), altar.getX()) + COARSE_MARGIN;
      this.minZ = Math.min(spawn.getZ(), altar.getZ()) - COARSE_MARGIN;
      this.maxZ = Math.max(spawn.getZ(), altar.getZ()) + COARSE_MARGIN;
    }

    long cellKey(int x, int z) {
      return packCell(Math.floorDiv(x, COARSE_STEP), Math.floorDiv(z, COARSE_STEP));
    }

    IslandFill floodFill(int startX, int startZ) {
      int ci = Math.floorDiv(startX, COARSE_STEP);
      int cj = Math.floorDiv(startZ, COARSE_STEP);
      Set<Long> visited = new HashSet<>();
      List<int[]> coast = new ArrayList<>();
      ArrayDeque<int[]> queue = new ArrayDeque<>();
      visited.add(packCell(ci, cj));
      queue.add(new int[] {ci, cj});
      boolean capped = false;
      while (!queue.isEmpty()) {
        int[] at = queue.poll();
        int x = at[0] * COARSE_STEP + COARSE_STEP / 2;
        int z = at[1] * COARSE_STEP + COARSE_STEP / 2;
        boolean touchesWater = false;
        for (int[] dir : DIRS) {
          int ni = at[0] + dir[0];
          int nj = at[1] + dir[1];
          int nx = ni * COARSE_STEP + COARSE_STEP / 2;
          int nz = nj * COARSE_STEP + COARSE_STEP / 2;
          if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
            continue;
          }
          if (!connectedByLand(x, z, nx, nz)) {
            touchesWater = true;
            continue;
          }
          long key = packCell(ni, nj);
          if (visited.add(key)) {
            if (visited.size() >= MAX_COARSE_CELLS) {
              capped = true;
              break;
            }
            queue.add(new int[] {ni, nj});
          }
        }
        if (touchesWater) {
          coast.add(new int[] {x, z});
        }
        if (capped) {
          break;
        }
      }
      return new IslandFill(visited, coast, capped);
    }

    /** True when the target cell is land and no continuous water gap exceeds MAX_SWIM blocks. */
    private boolean connectedByLand(int x1, int z1, int x2, int z2) {
      if (!isLand(x2, z2)) {
        return false;
      }
      int water = 0;
      for (int s = 1; s < COARSE_STEP / COARSE_SUBSTEP; s++) {
        int x = x1 + (x2 - x1) * s / (COARSE_STEP / COARSE_SUBSTEP);
        int z = z1 + (z2 - z1) * s / (COARSE_STEP / COARSE_SUBSTEP);
        if (isLand(x, z)) {
          water = 0;
        } else {
          water += COARSE_SUBSTEP;
          if (water > MAX_SWIM) {
            return false;
          }
        }
      }
      return true;
    }

    int longestWaterRun(int x1, int z1, int x2, int z2) {
      double distance = Math.hypot(x2 - x1, z2 - z1);
      int samples = Math.max(1, (int) Math.ceil(distance / COARSE_SUBSTEP));
      int run = 0;
      int longest = 0;
      for (int i = 0; i <= samples; i++) {
        double t = i / (double) samples;
        int x = (int) Math.round(x1 + (x2 - x1) * t);
        int z = (int) Math.round(z1 + (z2 - z1) * t);
        if (!isLand(x, z)) {
          run++;
          longest = Math.max(longest, run);
        } else {
          run = 0;
        }
      }
      return (int) Math.round(longest * distance / samples);
    }

    private boolean isLand(int x, int z) {
      long key = packCell(x, z);
      return landCache.computeIfAbsent(
          key,
          k ->
              generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random)
                  > seaLevel);
    }

    private static long packCell(int a, int b) {
      return ((long) a << 32) | (b & 0xFFFFFFFFL);
    }
  }
}
