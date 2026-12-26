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

/** A lump of hot stone, or of bog, on its way through the air. */
@Environment(EnvType.CLIENT)
final class LumpModel extends EntityModel<EntityRenderState> {
  LumpModel(ModelPart root) {
    super(root);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition core =
        root.addOrReplaceChild(
            "core",
            CubeListBuilder.create().texOffs(0, 0).addBox(-6, -6, -6, 12, 12, 12),
            PartPose.offset(0, 0, 0));
    core.addOrReplaceChild(
        "chip",
        CubeListBuilder.create().texOffs(0, 24).addBox(3, -8, -3, 5, 5, 5),
        PartPose.offset(0, 0, 0));
    return LayerDefinition.create(mesh, 64, 64);
  }
}
