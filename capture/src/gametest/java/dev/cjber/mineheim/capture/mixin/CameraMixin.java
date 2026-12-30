package dev.cjber.mineheim.capture.mixin;

import dev.cjber.mineheim.capture.Film;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts the camera where a shot that sees the player from outside wants it. */
@Mixin(Camera.class)
abstract class CameraMixin {
  @Shadow
  protected abstract void setPosition(Vec3 pos);

  @Shadow
  protected abstract void setRotation(float yaw, float pitch);

  @Inject(
      method = "update",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
  private void mineheim$place(DeltaTracker delta, CallbackInfo ci) {
    Film.View view = Film.outside;
    if (view != null) {
      setPosition(view.eye());
      setRotation(view.yaw(), view.pitch());
    }
  }

  @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
  private void mineheim$widen(float partialTicks, CallbackInfoReturnable<Float> fov) {
    Film.View view = Film.outside;
    if (view != null) {
      fov.setReturnValue(view.fov());
    }
  }
}
