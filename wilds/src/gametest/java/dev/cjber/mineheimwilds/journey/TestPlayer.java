package dev.cjber.mineheimwilds.journey;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** A survival player who has joined the test server and remembers what the action bar said. */
final class TestPlayer extends ServerPlayer {
  private final List<Component> messages = new ArrayList<>();

  private TestPlayer(ServerLevel level, CommonListenerCookie cookie) {
    super(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
  }

  static TestPlayer join(GameTestHelper helper, BlockPos pos) {
    ServerLevel level = helper.getLevel();
    CommonListenerCookie cookie =
        CommonListenerCookie.createInitial(
            new GameProfile(UUID.randomUUID(), "test-player"), false);
    TestPlayer player = new TestPlayer(level, cookie);
    var connection = new net.minecraft.network.Connection(PacketFlow.SERVERBOUND);
    new EmbeddedChannel(connection);
    level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
    player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
    player.setGameMode(GameType.SURVIVAL);
    player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
    return player;
  }

  void leave() {
    level().getServer().getPlayerList().remove(this);
  }

  @Override
  public void sendOverlayMessage(Component message) {
    messages.add(message);
    super.sendOverlayMessage(message);
  }

  /** The last action bar text since this was last asked, with its key alone, or nothing. */
  String told() {
    if (messages.isEmpty()) {
      return "nothing";
    }
    Component last = messages.getLast();
    messages.clear();
    return last.getContents() instanceof TranslatableContents text
        ? text.getKey()
        : last.getString();
  }
}
