package dev.cjber.mineheimwilds.mixin.sea;

import dev.cjber.mineheimwilds.sea.client.SeaClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtmosphericFogEnvironment.class)
abstract class AtmosphericFogMixin {
  @Inject(method = "setupFog", at = @At("TAIL"))
  private void mineheim_wilds$stormFog(
      FogData fog,
      Camera camera,
      ClientLevel level,
      float renderDistance,
      DeltaTracker deltaTracker,
      CallbackInfo info) {
    SeaClient.thicken(fog, renderDistance, deltaTracker.getGameTimeDeltaPartialTick(false));
  }
}
