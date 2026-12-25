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
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** A root that shoots out of the ground, twice bent. */
@Environment(EnvType.CLIENT)
final class RootModel extends EntityModel<EntityRenderState> {
  RootModel(ModelPart root) {
    super(root);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition spike =
        root.addOrReplaceChild(
            "spike",
            CubeListBuilder.create().texOffs(0, 0).addBox(-5, -9, -5, 10, 10, 10),
            PartPose.offset(0, 24, 0));
    PartDefinition middle =
        spike.addOrReplaceChild(
            "middle",
            CubeListBuilder.create().texOffs(0, 20).addBox(-3, -11, -3, 7, 12, 7),
            BossModel.turned(0, -8, 0, -8, 0, 7));
    middle.addOrReplaceChild(
        "tip",
        CubeListBuilder.create().texOffs(40, 0).addBox(-1, -11, -1, 3, 12, 3),
        BossModel.turned(0, -10, 0, -10, 0, 10));
    spike.addOrReplaceChild(
        "right_thorn",
        CubeListBuilder.create().texOffs(52, 0).addBox(-1, -7, -1, 3, 7, 3),
        BossModel.turned(-4, -4, 0, 0, 0, -50));
    spike.addOrReplaceChild(
        "left_thorn",
        CubeListBuilder.create().mirror().texOffs(52, 0).addBox(-2, -7, -1, 3, 7, 3),
        BossModel.turned(4, -4, 0, 0, 0, 50));
    return LayerDefinition.create(mesh, 64, 64);
  }
}
