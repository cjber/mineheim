package dev.cjber.mineheimwilds.mixin.sea;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.cjber.mineheimwilds.sea.client.SeaClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Shader packs draw their own fog by day and leave the game's aside, but they do fade the world
 * into the sky at the view distance Iris tells them.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CameraUniforms", remap = false)
abstract class IrisViewMixin {
  @ModifyReturnValue(method = "getRenderDistanceInBlocks", at = @At("RETURN"), require = 0)
  private static int mineheim_wilds$stormView(int blocks) {
    return Math.round(SeaClient.view(blocks, SeaClient.storm()));
  }
}
