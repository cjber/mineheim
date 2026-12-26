package dev.cjber.mineheimwilds.raid;

import com.mojang.authlib.GameProfile;
import dev.cjber.mineheimwilds.Progress;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.phys.AABB;

/** Open country far from the other tests, with a bed in the middle and somebody living there. */
final class Stage {
  private static final int CHUNKS = 4;

  final GameTestHelper helper;
  final ServerLevel level;
  final BlockPos bed;
  final ServerPlayer player;
  private final int number;
  private final Progress progress;
  private final List<ServerPlayer> players = new ArrayList<>();

  Stage(GameTestHelper helper, int number) {
    this.helper = helper;
    this.level = helper.getLevel();
    // Whatever a failed test left under way.
    raids().stop(level);
    // By night raiders could come by themselves before the test begins.
    clock(1000);
    this.number = number;
    this.progress = Progress.get(level.getServer());
    force(number, true);
    // Measured beside the bed, since that of an earlier run may still stand here.
    this.bed =
        level
            .getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(number * 2000 + 4, 0, 8))
            .east(4);
    BlockState state =
        Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
    level.setBlock(bed.south(), state.setValue(BedBlock.PART, BedPart.FOOT), 2);
    level.setBlock(bed, state.setValue(BedBlock.PART, BedPart.HEAD), 2);
    this.player = join();
  }

  private void force(int at, boolean forced) {
    int middle = at * 2000 >> 4;
    for (int x = -CHUNKS; x <= CHUNKS; x++) {
      for (int z = -CHUNKS; z <= CHUNKS; z++) {
        level.setChunkForced(middle + x, z, forced);
        if (forced) {
          level.getChunk(middle + x, z);
        }
      }
    }
  }

  ServerPlayer join() {
    MinecraftServer server = level.getServer();
    CommonListenerCookie cookie =
        CommonListenerCookie.createInitial(
            new GameProfile(UUID.randomUUID(), "viking" + players.size()), false);
    ServerPlayer joining =
        new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
    Connection connection = new Connection(PacketFlow.SERVERBOUND);
    new EmbeddedChannel(connection);
    server.getPlayerList().placeNewPlayer(connection, joining, cookie);
    joining.setGameMode(GameType.SURVIVAL);
    joining.snapTo(bed.getX() + 1.5, bed.getY(), bed.getZ() + 0.5);
    joining.setRespawnPosition(
        new ServerPlayer.RespawnConfig(
            LevelData.RespawnData.of(level.dimension(), bed, 0, 0), false),
        false);
    players.add(joining);
    return joining;
  }

  void ready() {
    boolean loaded = true;
    for (int x = -48; x <= 48; x += 16) {
      for (int z = -48; z <= 48; z += 16) {
        loaded &=
            level.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(bed.offset(x, 0, z)));
      }
    }
    if (!loaded) {
      // Tests tick far faster than chunks load from the disk.
      LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
    }
    helper.assertTrue(loaded, "chunks are loaded");
  }

  /** The world of an earlier run of the tests is used again. */
  void clear() {
    AABB area = AABB.ofSize(bed.getCenter(), 160, 60, 160);
    level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
  }

  /** Starts without a beaten boss. What the world knew comes back when this test ends. */
  void forgetProgress() {
    SavedDataStorage storage = level.getServer().overworld().getDataStorage();
    storage.set(Progress.TYPE, Progress.TYPE.constructor().get());
  }

  Raids raids() {
    return Raids.get(level.getServer());
  }

  Raid raid() {
    helper.assertValueEqual(1, raids().active().size(), "raids under way");
    return raids().active().getFirst();
  }

  List<Mob> raiders() {
    return raid().raiders.stream().map(id -> (Mob) level.getEntity(id)).toList();
  }

  void clock(long time) {
    Holder<WorldClock> clock =
        level
            .registryAccess()
            .lookupOrThrow(Registries.WORLD_CLOCK)
            .getOrThrow(WorldClocks.OVERWORLD);
    level.getServer().clockManager().setTotalTicks(clock, time);
  }

  void leave() {
    raids().stop(level);
    level.getServer().overworld().getDataStorage().set(Progress.TYPE, progress);
    players.forEach(level.getServer().getPlayerList()::remove);
    force(number, false);
  }
}
