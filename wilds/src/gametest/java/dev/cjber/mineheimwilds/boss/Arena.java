package dev.cjber.mineheimwilds.boss;

import com.mojang.authlib.GameProfile;
import dev.cjber.mineheimwilds.Boss;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A stone floor high over the other tests, with real players on it. The test ticks it by hand and
 * closes it in the same game tick, so that no other test ever meets its players.
 */
final class Arena implements AutoCloseable {
  private static final int HALF = 14;
  private static final int HEIGHT = 16;

  /** How far a sprinting player gets in a tick. */
  static final double SPRINT = 0.28;

  final ServerLevel level;
  private final BlockPos floor;
  private final List<ServerPlayer> players = new ArrayList<>();

  Arena(GameTestHelper helper) {
    level = helper.getLevel();
    floor = helper.absolutePos(new BlockPos(4, 0, 4)).above(60);
    for (BlockPos pos :
        BlockPos.betweenClosed(floor.offset(-HALF, -1, -HALF), floor.offset(HALF, -1, HALF))) {
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }

  BlockPos block(int x, int y, int z) {
    return floor.offset(x, y, z);
  }

  Vec3 at(double x, double y, double z) {
    return Vec3.atBottomCenterOf(floor).add(x, y, z);
  }

  void set(int x, int y, int z, Block block) {
    level.setBlock(block(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
  }

  List<BlockState> blocks() {
    List<BlockState> states = new ArrayList<>();
    for (BlockPos pos :
        BlockPos.betweenClosed(floor.offset(-HALF, -1, -HALF), floor.offset(HALF, HEIGHT, HALF))) {
      states.add(level.getBlockState(pos));
    }
    return states;
  }

  /** A boss at the back of the arena that has already roared, facing the middle. */
  BossMob boss(Boss which) {
    BossMob boss = Bosses.summon(level, block(0, -1, -9), which, at(0, 0, 0));
    boss.snapTo(at(0, 0, -9), 0, 0);
    while (boss.move() != null) {
      level.tickNonPassenger(boss);
    }
    return boss;
  }

  /** A player in survival, as the server has them. */
  ServerPlayer player(Vec3 at) {
    CommonListenerCookie cookie =
        CommonListenerCookie.createInitial(
            new GameProfile(UUID.randomUUID(), "arena" + players.size()), false);
    ServerPlayer player =
        new ServerPlayer(
            level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
    Connection connection = new Connection(PacketFlow.SERVERBOUND);
    new EmbeddedChannel(connection);
    level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
    players.add(player);
    player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
    player.setGameMode(GameType.SURVIVAL);
    // Facing the back of the arena, where the boss is.
    player.snapTo(at.x, at.y, at.z, 180, 0);
    player.setYHeadRot(180);
    player.setOnGround(true);
    return player;
  }

  /** Sends a player the land around them, and what they can see there. */
  void see(ServerPlayer player) {
    level.getChunkSource().move(player);
    player.connection.chunkSender.sendNextChunks(player);
    player.connection.handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(64));
    level.getChunkSource().move(player);
  }

  void raiseShield(ServerPlayer player) {
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
    player.startUsingItem(InteractionHand.OFF_HAND);
    for (int i = 0; i < 10; i++) {
      player.doTick();
    }
  }

  <T extends Entity> List<T> all(Class<T> type) {
    return level.getEntitiesOfClass(type, new AABB(floor).inflate(48));
  }

  void tick() {
    tick(e -> e instanceof BossMob || e instanceof BossMinion || e instanceof Spell);
  }

  /** A tick in which the boss stands still, but not what it called up. */
  void tickSpells() {
    tick(e -> e instanceof Spell);
  }

  private void tick(Predicate<Entity> what) {
    // What appears during a tick starts to tick in the next one, as in the game.
    List<Entity> ticking = all(Entity.class).stream().filter(what).toList();
    players.forEach(level::tickNonPassenger);
    ticking.forEach(level::tickNonPassenger);
    players.forEach(ServerPlayer::doTick);
  }

  @Override
  public void close() {
    players.forEach(level.getServer().getPlayerList()::remove);
    all(BossMob.class).forEach(Entity::discard);
    all(BossMinion.class).forEach(Entity::discard);
    all(Spell.class).forEach(Entity::discard);
    all(ItemEntity.class).forEach(Entity::discard);
    for (BlockPos pos :
        BlockPos.betweenClosed(floor.offset(-HALF, -1, -HALF), floor.offset(HALF, HEIGHT, HALF))) {
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
  }
}
