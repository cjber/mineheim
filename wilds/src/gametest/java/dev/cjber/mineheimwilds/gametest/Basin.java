package dev.cjber.mineheimwilds.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** A piece of deep sea far from the other tests, held in by glass. */
final class Basin {
  static final int DEPTH = 14;

  /** The first water block above the ground of the test world. */
  private static final int FLOOR = -60;

  final ServerLevel level;

  /** The top water block in the middle. */
  final BlockPos middle;

  /** Makes the player who joins, so that a test can change how they behave. */
  interface Sailor {
    ServerPlayer make(
        MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation settings);
  }

  /** Each basin needs a number of its own. The rim is how far the water reaches from the middle. */
  Basin(GameTestHelper helper, int number, int rim) {
    level = helper.getLevel();
    middle = new BlockPos(4000 + number * 512, FLOOR + DEPTH - 1, 4000);
    load(true);
    fillBiome(Biomes.DEEP_OCEAN, -96, 96);
    int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
    for (BlockPos pos :
        BlockPos.betweenClosed(
            middle.offset(-rim - 1, 1 - DEPTH, -rim - 1), middle.offset(rim + 1, 0, rim + 1))) {
      boolean wall =
          Math.abs(pos.getX() - middle.getX()) > rim || Math.abs(pos.getZ() - middle.getZ()) > rim;
      level.setBlock(pos, (wall ? Blocks.GLASS : Blocks.WATER).defaultBlockState(), quiet);
    }
  }

  /** Keeps the sea moving, wide enough for a serpent on its way out, or lets it be unloaded. */
  void load(boolean loaded) {
    for (int x = -6; x <= 5; x++) {
      for (int z = -6; z <= 5; z++) {
        level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, loaded);
      }
    }
  }

  /** Tests tick far faster than chunks load, so this gives them time as well. */
  boolean isLoaded() {
    for (int x = -6; x <= 5; x++) {
      for (int z = -6; z <= 5; z++) {
        if (!level.isPositionTickingWithEntitiesLoaded(
            ChunkPos.pack((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z))) {
          LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
          return false;
        }
      }
    }
    return true;
  }

  GameTestSequence begin(GameTestHelper helper) {
    return helper
        .startSequence()
        .thenWaitUntil(() -> helper.assertTrue(isLoaded(), "the sea is loaded"));
  }

  /** Sets the biome of whole chunks from one x to another, both counted from the middle. */
  void fillBiome(ResourceKey<Biome> biome, int fromX, int toX) {
    var holder = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
    var sampler = level.getChunkSource().randomState().sampler();
    for (int x = middle.getX() + fromX >> 4; x <= middle.getX() + toX >> 4; x++) {
      for (int z = middle.getZ() - 96 >> 4; z <= middle.getZ() + 96 >> 4; z++) {
        LevelChunk chunk = level.getChunk(x, z);
        chunk.fillBiomesFromNoise((bx, by, bz, noise) -> holder, sampler);
      }
    }
  }

  void storm(float rain, float thunder) {
    level.setRainLevel(rain);
    level.setThunderLevel(thunder);
  }

  Vec3 surface() {
    return Vec3.atBottomCenterOf(middle.above());
  }

  AbstractBoat boat() {
    AbstractBoat boat = EntityType.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
    boat.snapTo(surface().add(0, -0.3, 0));
    level.addFreshEntity(boat);
    return boat;
  }

  /** Someone who can be hunted, standing on a single plank in the middle. */
  ServerPlayer castaway() {
    return castaway(ServerPlayer::new);
  }

  ServerPlayer castaway(Sailor sailor) {
    level.setBlockAndUpdate(middle, Blocks.OAK_PLANKS.defaultBlockState());
    return player(sailor);
  }

  ServerPlayer player() {
    return player(ServerPlayer::new);
  }

  @SuppressWarnings("deprecation")
  private ServerPlayer player(Sailor sailor) {
    CommonListenerCookie cookie =
        CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "sailor"), false);
    ServerPlayer player =
        sailor.make(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
    Connection connection = new Connection(PacketFlow.SERVERBOUND);
    new EmbeddedChannel(connection);
    level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
    player.setGameMode(GameType.SURVIVAL);
    player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
    Vec3 at = surface();
    player.snapTo(at.x, at.y, at.z);
    return player;
  }

  void leave(ServerPlayer player) {
    player.stopRiding();
    level.getServer().getPlayerList().remove(player);
  }
}
