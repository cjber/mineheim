package dev.cjber.mineheimportals.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.cjber.mineheimportals.WoodenPortalBlock;
import dev.cjber.mineheimportals.WoodenPortalBlockEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Writes the portal name on the front and back of the top beam. */
@Environment(EnvType.CLIENT)
public final class WoodenPortalRenderer
    implements BlockEntityRenderer<WoodenPortalBlockEntity, WoodenPortalRenderer.State> {
  private static final float TEXT_Y = 2.625F;
  private static final float TEXT_DEPTH_OFFSET = 0.39F;
  private static final float TEXT_HEIGHT = 0.27F;
  private static final float TEXT_MAX_WIDTH = 1.80F;
  private static final int LINKED_COLOR = 0xEAFFF4;
  private static final int UNLINKED_COLOR = 0x3A2414;
  private static final int FULL_BRIGHT = 15728880;

  private final Font font;

  public WoodenPortalRenderer(BlockEntityRendererProvider.Context context) {
    this.font = context.font();
  }

  public static final class State extends BlockEntityRenderState {
    public String name = "";
    public boolean linked;
    public Direction facing = Direction.NORTH;
  }

  @Override
  public State createRenderState() {
    return new State();
  }

  @Override
  public void extractRenderState(
      WoodenPortalBlockEntity blockEntity,
      State state,
      float partialTicks,
      Vec3 cameraPosition,
      ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
    BlockEntityRenderer.super.extractRenderState(
        blockEntity, state, partialTicks, cameraPosition, breakProgress);
    state.name = blockEntity.getName();
    state.linked = blockEntity.getBlockState().getValue(WoodenPortalBlock.LINKED);
    state.facing = blockEntity.getBlockState().getValue(WoodenPortalBlock.FACING);
  }

  @Override
  public void submit(
      State state,
      PoseStack poseStack,
      SubmitNodeCollector submitNodeCollector,
      CameraRenderState camera) {
    if (state.name.isEmpty()) {
      return;
    }
    float width = this.font.width(state.name);
    float scale = TEXT_HEIGHT / this.font.lineHeight;
    if (width > 0.0F && width * scale > TEXT_MAX_WIDTH) {
      scale = TEXT_MAX_WIDTH / width;
    }
    int color = ARGB.opaque(state.linked ? LINKED_COLOR : UNLINKED_COLOR);
    int light = state.linked ? FULL_BRIGHT : state.lightCoords;
    submitFace(state, poseStack, submitNodeCollector, state.facing, scale, width, color, light);
    submitFace(
        state,
        poseStack,
        submitNodeCollector,
        state.facing.getOpposite(),
        scale,
        width,
        color,
        light);
  }

  private void submitFace(
      State state,
      PoseStack poseStack,
      SubmitNodeCollector submitNodeCollector,
      Direction normal,
      float scale,
      float width,
      int color,
      int light) {
    poseStack.pushPose();
    poseStack.translate(0.5F, TEXT_Y, 0.5F);
    poseStack.mulPose(Axis.YP.rotationDegrees(-normal.toYRot()));
    poseStack.translate(0.0F, 0.0F, TEXT_DEPTH_OFFSET);
    poseStack.scale(scale, -scale, scale);
    submitNodeCollector.submitText(
        poseStack,
        -width / 2.0F,
        -this.font.lineHeight / 2.0F,
        Component.literal(state.name).getVisualOrderText(),
        false,
        Font.DisplayMode.POLYGON_OFFSET,
        light,
        color,
        0,
        0);
    poseStack.popPose();
  }
}
