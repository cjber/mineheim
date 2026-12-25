package dev.cjber.mineheimwilds.journey;

import dev.cjber.mineheimwilds.MineheimWilds;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent when a player presses the key that calls their power. */
public record CallPowerPayload() implements CustomPacketPayload {
  public static final CallPowerPayload INSTANCE = new CallPowerPayload();
  public static final Type<CallPowerPayload> TYPE = new Type<>(MineheimWilds.id("call_power"));
  static final StreamCodec<ByteBuf, CallPowerPayload> CODEC = StreamCodec.unit(INSTANCE);

  @Override
  public Type<CallPowerPayload> type() {
    return TYPE;
  }
}
