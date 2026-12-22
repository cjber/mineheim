package dev.cjber.mineheimfixes;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class MineheimFixesClient implements ClientModInitializer {
  private static SkillRules rules;

  /** The joined server's rules, or null on a server without Mineheim Fixes. */
  public static SkillRules rules() {
    return rules;
  }

  @Override
  public void onInitializeClient() {
    ClientPlayNetworking.registerGlobalReceiver(
        SkillRules.TYPE, (payload, context) -> rules = payload);
    ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> rules = null);
  }
}
