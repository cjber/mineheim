package dev.cjber.mineheimwilds.sea.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

final class SerpentHeadModel extends EntityModel<SerpentRenderState> {
  private static final float GAPE = 0.75f;

  private final ModelPart jaw;

  SerpentHeadModel(ModelPart root) {
    super(root);
    jaw = root.getChild("jaw");
  }

  @Override
  public void setupAnim(SerpentRenderState state) {
    super.setupAnim(state);
    jaw.xRot = state.jaw * GAPE;
  }
}
