package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** A small tree that Rotvid wakes. */
@Environment(EnvType.CLIENT)
final class SaplingModel extends EntityModel<LivingEntityRenderState> {
  private final ModelPart body;
  private final ModelPart leaves;
  private final ModelPart rightArm;
  private final ModelPart leftArm;
  private final ModelPart rightLeg;
  private final ModelPart leftLeg;

  SaplingModel(ModelPart root) {
    super(root);
    body = root.getChild("body");
    leaves = body.getChild("leaves");
    rightArm = body.getChild("right_arm");
    leftArm = body.getChild("left_arm");
    rightLeg = root.getChild("right_leg");
    leftLeg = root.getChild("left_leg");
  }

  @Override
  public void setupAnim(LivingEntityRenderState state) {
    super.setupAnim(state);
    float step = Mth.cos(state.walkAnimationPos * 0.9F) * Math.min(1, state.walkAnimationSpeed * 2);
    float sway = Mth.cos(state.ageInTicks * 0.3F);
    rightLeg.xRot = step;
    leftLeg.xRot = -step;
    body.zRot = step * 0.15F;
    leaves.zRot = sway * 0.05F;
    // Its arms are always up, ready to scratch.
    rightArm.xRot = -1.9F + sway * 0.3F;
    leftArm.xRot = -1.9F - sway * 0.3F;
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(40, 0).addBox(-3, -9, -3, 6, 9, 6),
            PartPose.offset(0, 18, 0));
    body.addOrReplaceChild(
        "leaves",
        CubeListBuilder.create().texOffs(0, 0).addBox(-5, -6, -5, 10, 7, 10),
        PartPose.offset(0, -8, 0));
    body.addOrReplaceChild(
        "right_arm",
        CubeListBuilder.create().texOffs(40, 15).addBox(-2, 0, -1, 2, 9, 2),
        BossModel.turned(-3, -6, 0, 0, 0, 18));
    body.addOrReplaceChild(
        "left_arm",
        CubeListBuilder.create().mirror().texOffs(40, 15).addBox(0, 0, -1, 2, 9, 2),
        BossModel.turned(3, -6, 0, 0, 0, -18));
    root.addOrReplaceChild(
        "right_leg",
        CubeListBuilder.create().texOffs(48, 15).addBox(-1, 0, -1, 2, 7, 2),
        PartPose.offset(-2, 17, 0));
    root.addOrReplaceChild(
        "left_leg",
        CubeListBuilder.create().mirror().texOffs(48, 15).addBox(-1, 0, -1, 2, 7, 2),
        PartPose.offset(2, 17, 0));
    return LayerDefinition.create(mesh, 64, 32);
  }
}
