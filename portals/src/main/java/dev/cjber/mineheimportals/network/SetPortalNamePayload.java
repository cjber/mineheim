package dev.cjber.mineheimportals.network;

import dev.cjber.mineheimportals.MineheimPortals;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sends the name the player typed for a portal. */
public record SetPortalNamePayload(BlockPos pos, String name) implements CustomPacketPayload {
  public static final Type<SetPortalNamePayload> TYPE =
      new Type<>(Identifier.fromNamespaceAndPath(MineheimPortals.MOD_ID, "set_name"));

  public static final StreamCodec<ByteBuf, SetPortalNamePayload> CODEC =
      StreamCodec.composite(
          BlockPos.STREAM_CODEC,
          SetPortalNamePayload::pos,
          ByteBufCodecs.STRING_UTF8,
          SetPortalNamePayload::name,
          SetPortalNamePayload::new);

  @Override
  public Type<? extends CustomPacketPayload> type() {
    return TYPE;
  }
}
