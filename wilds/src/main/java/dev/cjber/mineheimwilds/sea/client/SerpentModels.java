package dev.cjber.mineheimwilds.sea.client;

import dev.cjber.mineheimwilds.MineheimWilds;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The shapes. Each is centred on its own middle and faces north. */
final class SerpentModels {
  static final ModelLayerLocation HEAD = layer("head");
  static final ModelLayerLocation LARGE = layer("large");
  static final ModelLayerLocation MEDIUM = layer("medium");
  static final ModelLayerLocation SMALL = layer("small");
  static final ModelLayerLocation TAIL = layer("tail");

  private static final int LENGTH = 22;

  private SerpentModels() {}

  private static ModelLayerLocation layer(String name) {
    return new ModelLayerLocation(MineheimWilds.id("serpent"), name);
  }

  static LayerDefinition head() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    root.addOrReplaceChild(
        "skull",
        CubeListBuilder.create()
            .texOffs(0, 0)
            .addBox(-7, -6, -6, 14, 10, 13)
            .texOffs(0, 23)
            .addBox(-5, -3, -17, 10, 6, 11)
            .texOffs(0, 55)
            .addBox(-5, 3, -17, 10, 2, 10)
            .texOffs(54, 0)
            .addBox(-8, -8, -8, 4, 3, 7)
            .texOffs(54, 0)
            .mirror()
            .addBox(4, -8, -8, 4, 3, 7),
        PartPose.ZERO);
    root.addOrReplaceChild(
        "jaw",
        CubeListBuilder.create().texOffs(0, 40).addBox(-4, 0, -12, 8, 3, 12),
        PartPose.offset(0, 3, -4));
    root.addOrReplaceChild(
        "right_horn",
        CubeListBuilder.create().texOffs(54, 10).addBox(-1.5f, -1.5f, 0, 3, 3, 10),
        PartPose.offsetAndRotation(-5, -5, 4, 0.45f, -0.2f, 0));
    root.addOrReplaceChild(
        "left_horn",
        CubeListBuilder.create().texOffs(54, 10).mirror().addBox(-1.5f, -1.5f, 0, 3, 3, 10),
        PartPose.offsetAndRotation(5, -5, 4, 0.45f, 0.2f, 0));
    root.addOrReplaceChild(
        "right_frill",
        CubeListBuilder.create().texOffs(84, 0).addBox(0, -6, 0, 0, 13, 10),
        PartPose.offsetAndRotation(-7, 0, 3, 0, -0.7f, 0));
    root.addOrReplaceChild(
        "left_frill",
        CubeListBuilder.create().texOffs(84, 0).addBox(0, -6, 0, 0, 13, 10),
        PartPose.offsetAndRotation(7, 0, 3, 0, 0.7f, 0));
    root.addOrReplaceChild(
        "crest",
        CubeListBuilder.create().texOffs(54, 24).addBox(0, -13, -4, 0, 7, 14),
        PartPose.ZERO);
    return LayerDefinition.create(mesh, 256, 128);
  }

  /** A length of body, by size: 0 is the thickest. */
  static LayerDefinition body(int size) {
    int width = new int[] {17, 14, 10}[size];
    float half = width / 2f;
    CubeListBuilder cubes =
        CubeListBuilder.create()
            .texOffs(new int[] {0, 128, 128}[size], new int[] {67, 0, 36}[size])
            .addBox(-half, -half, -LENGTH / 2f, width, width, LENGTH);
    if (size == 2) {
      cubes.texOffs(200, 30).addBox(0, -half - 6, -8, 0, 6, 16);
    } else {
      cubes.texOffs(200, 0).addBox(0, -half - 9, -10, 0, 9, 20);
    }
    MeshDefinition mesh = new MeshDefinition();
    mesh.getRoot().addOrReplaceChild("body", cubes, PartPose.ZERO);
    return LayerDefinition.create(mesh, 256, 128);
  }

  static LayerDefinition tail() {
    MeshDefinition mesh = new MeshDefinition();
    mesh.getRoot()
        .addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(128, 68)
                .addBox(-3, -3, -LENGTH / 2f, 6, 6, LENGTH)
                .texOffs(200, 55)
                .addBox(0, -10, 0, 0, 20, 20),
            PartPose.ZERO);
    return LayerDefinition.create(mesh, 256, 128);
  }
}
