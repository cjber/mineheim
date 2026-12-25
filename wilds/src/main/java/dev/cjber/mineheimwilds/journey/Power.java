package dev.cjber.mineheimwilds.journey;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.Tier;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The power a player holds, with the game times its strength ends and it can be called again. A
 * power that was just taken carries over the rest of the one before, so swapping saves no time.
 */
public record Power(Tier tier, long activeUntil, long readyAt) {
  public static final int ACTIVE_TICKS = 5 * 60 * 20;
  public static final int REST_TICKS = 20 * 60 * 20;

  static final Codec<Power> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  Tier.CODEC.fieldOf("tier").forGetter(Power::tier),
                  Codec.LONG.fieldOf("active_until").forGetter(Power::activeUntil),
                  Codec.LONG.fieldOf("ready_at").forGetter(Power::readyAt))
              .apply(instance, Power::new));

  static final StreamCodec<ByteBuf, Power> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

  public Boss boss() {
    return Journey.boss(tier);
  }

  public Component title() {
    return Component.translatable("power.mineheim_wilds." + boss().id());
  }

  public boolean active(long now) {
    return now < activeUntil;
  }

  public boolean ready(long now) {
    return now >= readyAt;
  }

  /** Ticks until the power ends if it is active, otherwise until it can be called. */
  public int remaining(long now) {
    return (int) Math.max(0, (active(now) ? activeUntil : readyAt) - now);
  }

  Power called(long now) {
    return new Power(tier, now + ACTIVE_TICKS, now + ACTIVE_TICKS + REST_TICKS);
  }

  /** Cut short: the rest starts now. */
  Power ended(long now) {
    return new Power(tier, now, now + REST_TICKS);
  }
}
