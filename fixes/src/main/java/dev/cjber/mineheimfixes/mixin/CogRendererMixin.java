package dev.cjber.mineheimfixes.mixin;

import com.caesiusleo.shippyships.client.CogModel;
import com.caesiusleo.shippyships.client.CogRenderState;
import com.caesiusleo.shippyships.client.CogRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An unfinished cog stands over its builder, so on a pier its deck hid the builder and the player
 * working at it. While the camera is that close, the hull is drawn see-through.
 */
@Mixin(CogRenderer.class)
abstract class CogRendererMixin {
  /** Blocks from the builder within which the camera can be in or under the hull. */
  @Unique private static final double MINEHEIM$NEAR = 8.0;

  @Unique private static final int MINEHEIM$SEE_THROUGH = 0x28FFFFFF;

  @Shadow @Final private CogModel model;

  @Inject(
      method =
          "submit(Lcom/caesiusleo/shippyships/client/CogRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
      at = @At("HEAD"),
      cancellable = true)
  private void mineheim$seeThroughWhileBuilding(
      CogRenderState state,
      PoseStack pose,
      SubmitNodeCollector collector,
      CameraRenderState camera,
      CallbackInfo callback) {
    // A modded wood brings its own texture, which the original renderer looks up.
    if (!state.underConstruction
        || state.moddedWoodId != null
        || camera.pos.distanceToSqr(state.x, state.y, state.z) > MINEHEIM$NEAR * MINEHEIM$NEAR) {
      return;
    }
    pose.pushPose();
    pose.mulPose(Axis.YP.rotationDegrees(180.0F - state.yRot));
    pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
    pose.translate(0.0F, -1.5F, 0.0F);
    collector.submitModel(
        model,
        state,
        pose,
        RenderTypes.entityTranslucent(state.woodType.getTexture(), false),
        state.lightCoords,
        OverlayTexture.NO_OVERLAY,
        MINEHEIM$SEE_THROUGH,
        null,
        state.outlineColor,
        null);
    pose.popPose();
    callback.cancel();
  }
}
