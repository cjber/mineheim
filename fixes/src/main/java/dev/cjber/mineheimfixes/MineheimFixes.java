package dev.cjber.mineheimfixes;

import com.coolerpromc.experienceskills.config.ModGeneralConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class MineheimFixes implements ModInitializer {
  @Override
  public void onInitialize() {
    PayloadTypeRegistry.clientboundPlay().register(SkillRules.TYPE, SkillRules.CODEC);
    // Experience Skills keeps these settings on the server, so the Skills screen is told them.
    ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
      if (ServerPlayNetworking.canSend(listener, SkillRules.TYPE)) {
        sender.sendPacket(
            new SkillRules(
                ModGeneralConfig.TRANSFER_ENABLED.get(),
                ModGeneralConfig.TRANSFER_EFFICIENCY.get(),
                ModGeneralConfig.BOTTLING_ENABLED.get(),
                ModGeneralConfig.BOTTLE_XP.get()));
      }
    });
  }
}
