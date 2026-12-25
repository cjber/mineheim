package dev.cjber.mineheimwilds.client.journey;

import com.mojang.blaze3d.platform.InputConstants;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.journey.CallPowerPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;

/** The key that calls a power, and what the screen shows of powers and altars. */
public final class JourneyClient {
  static final KeyMapping CALL_POWER =
      KeyMappingHelper.registerKeyMapping(
          new KeyMapping(
              "key.mineheim_wilds.call_power", InputConstants.KEY_B, KeyMapping.Category.GAMEPLAY));

  private JourneyClient() {}

  public static void register() {
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      while (CALL_POWER.consumeClick()) {
        ClientPlayNetworking.send(CallPowerPayload.INSTANCE);
      }
    });
    HudElementRegistry.attachElementAfter(
        VanillaHudElements.MOB_EFFECTS, MineheimWilds.id("power"), new PowerHud());
    HudElementRegistry.attachElementAfter(
        VanillaHudElements.CROSSHAIR, MineheimWilds.id("look_label"), new LookLabel());
  }
}
