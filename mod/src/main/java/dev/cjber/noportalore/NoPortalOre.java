package dev.cjber.noportalore;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * Entry point. The rule itself runs from a mixin on Entity#canUsePortal; this only drops a player's
 * state when they leave.
 */
public final class NoPortalOre implements ModInitializer {
  public static final String MOD_ID = "noportalore";

  @Override
  public void onInitialize() {
    ServerPlayConnectionEvents.DISCONNECT.register(
        (handler, server) -> PortalRule.forget(handler.getPlayer()));
  }
}
