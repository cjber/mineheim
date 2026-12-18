package dev.cjber.mineheim.capture.mixin;

import dev.cjber.mineheim.capture.Film;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** While filming, the shader's clock is the film's rather than the real time. */
@Mixin(targets = "net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer", remap = false)
abstract class IrisTimerMixin {
  @ModifyVariable(method = "beginFrame", at = @At("HEAD"), argsOnly = true)
  private long mineheim$filmClock(long frameStartTime) {
    long clock = Film.shaderClock;
    return clock < 0 ? frameStartTime : clock;
  }
}
