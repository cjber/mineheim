package dev.cjber.mineheimportals.network;

import dev.cjber.mineheimportals.MineheimPortals;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Opens the naming screen on a player. */
public record OpenPortalScreenPayload(BlockPos pos, String name) implements CustomPacketPayload {
  public static final Type<OpenPortalScreenPayload> TYPE =
      new Type<>(Identifier.fromNamespaceAndPath(MineheimPortals.MOD_ID, "open_screen"));

  public static final StreamCodec<ByteBuf, OpenPortalScreenPayload> CODEC =
      StreamCodec.composite(
          BlockPos.STREAM_CODEC,
          OpenPortalScreenPayload::pos,
          ByteBufCodecs.STRING_UTF8,
          OpenPortalScreenPayload::name,
          OpenPortalScreenPayload::new);

  @Override
  public Type<? extends CustomPacketPayload> type() {
    return TYPE;
  }
}
