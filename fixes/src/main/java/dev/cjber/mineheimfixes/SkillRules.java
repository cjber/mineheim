package dev.cjber.mineheimfixes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The server's Experience Skills settings that decide what a transfer or a bottle does. */
public record SkillRules(boolean transfers, double efficiency, boolean bottling, int bottleXp)
    implements CustomPacketPayload {
  public static final CustomPacketPayload.Type<SkillRules> TYPE =
      new CustomPacketPayload.Type<>(
          Identifier.fromNamespaceAndPath("mineheim_fixes", "skill_rules"));
  public static final StreamCodec<RegistryFriendlyByteBuf, SkillRules> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.BOOL,
          SkillRules::transfers,
          ByteBufCodecs.DOUBLE,
          SkillRules::efficiency,
          ByteBufCodecs.BOOL,
          SkillRules::bottling,
          ByteBufCodecs.VAR_INT,
          SkillRules::bottleXp,
          SkillRules::new);

  /**
   * Points the receiving skill gains for the points taken, rounded down as Experience Skills does.
   */
  public int received(int moved) {
    return (int) Math.floor(moved * efficiency);
  }

  @Override
  public CustomPacketPayload.Type<SkillRules> type() {
    return TYPE;
  }
}
