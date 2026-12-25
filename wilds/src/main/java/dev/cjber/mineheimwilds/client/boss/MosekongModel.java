package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** A toad king of the bog with one eye and a crown of old iron. */
@Environment(EnvType.CLIENT)
final class MosekongModel extends BossModel {
  MosekongModel(ModelPart root) {
    super(root, root.getChild("body").getChild("head"), idle(), walk(), death());
    move(
        "roar",
        Motion.once(44)
            .turn("body", 8, 12, 0, 0, 16, -14, 0, 0, 20, 10, 0, 0, 34, 10, 0, 0)
            .shift("body", 8, 0, -3, 0, 16, 0, 2, 0, 20, 0, -1, 0, 34, 0, -1, 0)
            .turn(
                "head", 8, 10, 0, 0, 16, -16, 0, 0, 20, -18, 0, 0, 24, -20, 7, 0, 28, -18, -7, 0,
                32, -20, 5, 0, 36, -10, 0, 0)
            .turn("jaw", 16, 4, 0, 0, 20, 40, 0, 0, 33, 36, 0, 0, 38, 0, 0, 0, 44, 0, 0, 0)
            .turnBoth("arm", 8, 0, 0, 0, 16, -40, 0, 50, 20, 10, 0, 44, 34, 10, 0, 40)
            .shift("lid", 16, 0, 1.5F, 0, 34, 0, 1.5F, 0));

    move(
        "slam",
        Motion.once(40)
            .turn("body", 6, 6, 0, 0, 14, -18, 0, 0, 19, -20, 0, 0, 22, 30, 0, 0, 29, 28, 0, 0)
            .shift("body", 6, 0, -3, 0, 14, 0, 2, 0, 19, 0, 3, 0, 22, 0, -4, 0, 29, 0, -4, 0)
            .turnBoth(
                "arm", 6, -40, 0, 0, 14, -150, 0, -6, 19, -165, 0, -8, 22, -84, 0, -14, 29, -80, 0,
                -14)
            .turn("head", 14, 12, 0, 0, 22, -16, 0, 0, 29, -14, 0, 0)
            .turn("jaw", 14, 14, 0, 0, 19, 18, 0, 0, 22, 0, 0, 0, 40, 0, 0, 0));

    move(
        "backhand",
        Motion.once(30)
            .turn("body", 6, 4, -26, 0, 11, 6, -44, 0, 13, 6, -46, 0, 16, 6, 34, 0, 20, 4, 46, 0)
            .turn(
                "right_arm",
                6,
                -40,
                0,
                0,
                11,
                -76,
                0,
                -26,
                13,
                -76,
                0,
                -28,
                16,
                -80,
                0,
                40,
                20,
                -70,
                0,
                66)
            .turn("left_arm", 11, 10, 0, -20, 16, 0, 0, -30, 20, 0, 0, -20)
            .turn("head", 11, 0, 26, 0, 16, 0, -18, 0, 20, 0, -28, 0));

    move(
        "leap",
        Motion.once(80)
            .turn(
                "body", 8, 14, 0, 0, 18, 18, 0, 0, 22, -16, 0, 0, 28, -6, 0, 0, 33, 14, 0, 0, 60,
                14, 0, 0)
            .shift(
                "body", 8, 0, -5, 0, 18, 0, -7, 0, 21, 0, 2, 0, 28, 0, 0, 0, 60, 0, 0, 0, 80, 0, 0,
                0)
            .turnBoth(
                "leg", 8, 0, 0, 0, 18, -4, 0, 0, 22, 60, 0, 0, 28, 30, 0, 0, 33, -30, 0, 0, 60, -30,
                0, 0)
            .turnBoth(
                "arm", 8, 30, 0, 10, 18, 50, 0, 14, 22, -40, 0, 20, 28, -130, 0, 10, 60, -130, 0,
                10)
            .turn("head", 8, -14, 0, 0, 18, -20, 0, 0, 22, 4, 0, 0, 33, -10, 0, 0, 60, -10, 0, 0)
            .turn("jaw", 18, 0, 0, 0, 22, 24, 0, 0, 60, 24, 0, 0));

    move(
        "spew",
        Motion.once(40)
            .turn("body", 8, -8, 0, 0, 16, -14, 0, 0, 20, 14, 0, 0, 27, 12, 0, 0)
            .turn("head", 8, -10, 0, 0, 16, -24, 0, 0, 20, 4, 0, 0, 27, 0, 0, 0)
            .turn(
                "jaw", 8, -3, 0, 0, 16, -3, 0, 0, 19, 44, 0, 0, 26, 40, 0, 0, 31, 0, 0, 0, 40, 0, 0,
                0)
            .turnBoth("arm", 16, 20, 0, 20, 20, 34, 0, 24, 27, 30, 0, 20)
            .shift("lid", 16, 0, -3, 0, 20, 0, 1, 0, 27, 0, 0, 0, 40, 0, 0, 0));

    move(
        "land",
        Motion.once(22)
            .turn("body", 0, 14, 0, 0, 2, 28, 0, 0, 10, 16, 0, 0)
            .shift("body", 0, 0, 0, 0, 2, 0, -8, 0, 10, 0, -5, 0)
            .turnBoth("arm", 0, -130, 0, 10, 2, -60, 0, 24, 10, -46, 0, 16)
            .turn("head", 0, -10, 0, 0, 2, -14, 0, 0, 10, -8, 0, 0)
            .turn("jaw", 0, 24, 0, 0, 3, 8, 0, 0, 10, 6, 0, 0));
  }

  private static Motion idle() {
    return Motion.loop(80)
        .shift("body", 0, 0, 0, 0, 40, 0, 0.7F, 0, 80, 0, 0, 0)
        .turn("jaw", 0, 4, 0, 0, 40, 9, 0, 0, 80, 4, 0, 0)
        .turnBoth("arm", 0, 0, 0, 0, 40, 0, 0, 4, 80, 0, 0, 0)
        .shift("lid", 0, 0, 0, 0, 62, 0, 0, 0, 65, 0, -5, 0, 67, 0, -5, 0, 70, 0, 0, 0, 80, 0, 0, 0)
        .turn("weed", 0, 4, 0, 0, 40, -6, 0, 0, 80, 4, 0, 0);
  }

  private static Motion walk() {
    return Motion.loop(20)
        .turn("right_leg", 0, -28, 0, 0, 10, 26, 0, 0, 20, -28, 0, 0)
        .turn("left_leg", 0, 26, 0, 0, 10, -28, 0, 0, 20, 26, 0, 0)
        .shift("right_leg", 0, 0, 0, 0, 10, 0, 0, 0, 15, 0, 3, 0, 20, 0, 0, 0)
        .shift("left_leg", 0, 0, 0, 0, 5, 0, 3, 0, 10, 0, 0, 0, 20, 0, 0, 0)
        .turn("body", 0, 6, -6, 0, 5, 6, 0, 6, 10, 6, 6, 0, 15, 6, 0, -6, 20, 6, -6, 0)
        .shift("body", 0, 0, 0, 0, 5, 0, 1.5F, 0, 10, 0, 0, 0, 15, 0, 1.5F, 0, 20, 0, 0, 0)
        .turn("right_arm", 0, 26, 0, 0, 10, -36, 0, 0, 20, 26, 0, 0)
        .turn("left_arm", 0, -36, 0, 0, 10, 26, 0, 0, 20, -36, 0, 0)
        .turn("head", 0, -4, 0, 0, 20, -4, 0, 0);
  }

  private static Motion death() {
    return Motion.held(50)
        .turn(
            "body", 8, -16, 0, 0, 18, 4, 0, 8, 28, 40, 0, 0, 32, 36, 0, 0, 36, 38, 0, 0, 50, 38, 0,
            0)
        .shift("body", 8, 0, 0, 0, 18, 0, -2, 0, 28, 0, -9, -3, 32, 0, -8, -3, 50, 0, -11, -3)
        .turn("head", 8, -24, 0, 0, 18, 10, 14, 0, 28, -14, 6, 8, 50, -10, 6, 12)
        .turn("jaw", 8, 36, 0, 0, 20, 10, 0, 0, 28, 16, 0, 0, 50, 14, 0, 0)
        .shift("lid", 20, 0, 0, 0, 34, 0, -3, 0, 46, 0, -7, 0, 50, 0, -7, 0)
        .turnBoth("arm", 8, -40, 0, 50, 18, -10, 0, 20, 28, -70, 0, 60, 50, -66, 0, 66)
        .turnBoth("leg", 18, 0, 0, 0, 28, 20, 0, 20, 50, 20, 0, 24);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(0, 0)
                .addBox(-13, -22, -9, 26, 25, 20)
                .texOffs(142, 56)
                .addBox(-11, -25, -2, 22, 4, 14),
            PartPose.offset(0, 8, 2));
    PartDefinition head =
        body.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(92, 0).addBox(-12, -14, -13, 24, 13, 17),
            PartPose.offset(0, -16, -6));
    PartDefinition eye =
        head.addOrReplaceChild(
            "eye",
            CubeListBuilder.create().texOffs(222, 0).addBox(-4, -4, -2, 8, 8, 4),
            PartPose.offset(0, -9, -13));
    eye.addOrReplaceChild(
        "lid",
        CubeListBuilder.create().texOffs(144, 30).addBox(-5, -2, -3, 10, 3, 5),
        PartPose.offset(0, -4, -1));
    PartDefinition jaw =
        head.addOrReplaceChild(
            "jaw",
            CubeListBuilder.create().texOffs(0, 45).addBox(-13, 0, -16, 26, 6, 18),
            PartPose.offset(0, -2, 2));
    jaw.addOrReplaceChild(
        "right_tusk",
        CubeListBuilder.create().texOffs(222, 12).addBox(-1, -8, -2, 3, 9, 3),
        turned(-9, 1, -15, 0, 0, -8));
    jaw.addOrReplaceChild(
        "left_tusk",
        CubeListBuilder.create().mirror().texOffs(222, 12).addBox(-2, -8, -2, 3, 9, 3),
        turned(9, 1, -15, 0, 0, 8));
    jaw.addOrReplaceChild(
        "weed",
        CubeListBuilder.create().texOffs(214, 53).addBox(-10, 0, 0, 20, 9, 0),
        PartPose.offset(0, 6, -14));
    head.addOrReplaceChild(
        "iron_crown",
        CubeListBuilder.create().texOffs(92, 30).addBox(-7, -8, -6, 14, 9, 12),
        PartPose.offset(0, -14, -4));
    PartDefinition rightArm =
        body.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(174, 29).addBox(-8, -3, -4, 9, 18, 9),
            turned(-12, -15, -3, 0, 0, 8));
    PartDefinition leftArm =
        body.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().mirror().texOffs(174, 29).addBox(-1, -3, -4, 9, 18, 9),
            turned(12, -15, -3, 0, 0, -8));
    rightArm.addOrReplaceChild(
        "right_fist",
        CubeListBuilder.create().texOffs(174, 0).addBox(-6, 0, -6, 12, 17, 12),
        turned(-4, 14, 0, 0, 0, -8));
    leftArm.addOrReplaceChild(
        "left_fist",
        CubeListBuilder.create().mirror().texOffs(174, 0).addBox(-6, 0, -6, 12, 17, 12),
        turned(4, 14, 0, 0, 0, 8));
    root.addOrReplaceChild(
        "right_leg",
        CubeListBuilder.create()
            .texOffs(210, 29)
            .addBox(-6, -2, -7, 10, 12, 12)
            .texOffs(88, 51)
            .addBox(-8, 10, -12, 11, 4, 16),
        PartPose.offset(-9, 10, 5));
    root.addOrReplaceChild(
        "left_leg",
        CubeListBuilder.create()
            .mirror()
            .texOffs(210, 29)
            .addBox(-4, -2, -7, 10, 12, 12)
            .texOffs(88, 51)
            .addBox(-3, 10, -12, 11, 4, 16),
        PartPose.offset(9, 10, 5));
    return LayerDefinition.create(mesh, 256, 128);
  }
}
