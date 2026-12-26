package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** A giant of charred stone with a fire in its chest and a sword of embers. */
@Environment(EnvType.CLIENT)
final class SolbrandModel extends BossModel {
  SolbrandModel(ModelPart root) {
    super(root, root.getChild("body").getChild("chest").getChild("head"), idle(), walk(), death());
    move(
        "roar",
        Motion.once(46)
            .turn("chest", 8, 14, 0, 0, 17, -16, 0, 0, 22, -14, 0, 0, 36, -12, 0, 0)
            .turn(
                "head", 8, 16, 0, 0, 17, -8, 0, 0, 22, -26, 0, 0, 26, -26, 8, 0, 30, -26, -8, 0, 34,
                -24, 0, 0)
            .turn("right_arm", 8, -20, 0, 0, 17, -130, 0, 34, 22, -150, 0, 30, 36, -146, 0, 30)
            .turn("sword", 17, 60, 0, 0, 22, 64, 0, 0, 36, 60, 0, 0)
            .turn("left_arm", 8, -30, 0, 0, 17, -40, 0, -50, 22, 10, 0, -56, 36, 8, 0, -50)
            .turn("left_forearm", 17, -60, 0, 0, 22, -50, 0, 0, 36, -50, 0, 0));

    move(
        "sweep",
        Motion.once(46)
            .turn(
                "body", 8, 0, 12, 0, 13, 0, 18, 0, 15, 0, 18, 0, 18, 0, -8, 0, 23, 0, -18, 0, 34, 0,
                -8, 0)
            .turn(
                "chest", 8, 4, 30, 0, 13, 6, 52, 0, 15, 6, 54, 0, 18, 10, -14, 0, 23, 8, -52, 0, 34,
                4, -20, 0)
            .turn("head", 13, 0, -46, 0, 15, 0, -48, 0, 18, 0, 10, 0, 23, 0, 40, 0, 34, 0, 14, 0)
            .turn(
                "right_arm",
                8,
                -50,
                0,
                30,
                13,
                -72,
                0,
                56,
                15,
                -72,
                0,
                58,
                18,
                -72,
                0,
                14,
                23,
                -70,
                0,
                -14,
                34,
                -30,
                0,
                0)
            .turn("sword", 8, 30, 0, 40, 13, 58, 0, 84, 18, 58, 0, 90, 23, 56, 0, 90, 34, 20, 0, 40)
            .turn("left_arm", 13, -40, 0, 20, 18, 16, 0, -30, 23, 24, 0, -36, 34, 8, 0, -10));

    move(
        "sweep_fast",
        Motion.once(46)
            .turn(
                "body", 8, 0, 12, 0, 13, 0, 18, 0, 15, 0, 18, 0, 18, 0, -8, 0, 23, 0, -18, 0, 28, 0,
                -18, 0, 32, 0, 8, 0, 37, 0, 16, 0)
            .turn(
                "chest", 8, 4, 30, 0, 13, 6, 52, 0, 15, 6, 54, 0, 18, 10, -14, 0, 23, 8, -52, 0, 28,
                8, -56, 0, 32, 10, 14, 0, 37, 6, 46, 0)
            .turn(
                "head", 13, 0, -46, 0, 15, 0, -48, 0, 18, 0, 10, 0, 23, 0, 40, 0, 28, 0, 42, 0, 32,
                0, -8, 0, 37, 0, -34, 0)
            .turn(
                "right_arm",
                8,
                -50,
                0,
                30,
                13,
                -72,
                0,
                56,
                15,
                -72,
                0,
                58,
                18,
                -72,
                0,
                14,
                23,
                -70,
                0,
                -14,
                28,
                -72,
                0,
                -18,
                32,
                -74,
                0,
                14,
                37,
                -60,
                0,
                50)
            .turn("sword", 8, 30, 0, 40, 13, 58, 0, 84, 18, 58, 0, 90, 23, 56, 0, 90, 37, 50, 0, 84)
            .turn(
                "left_arm",
                13,
                -40,
                0,
                20,
                18,
                16,
                0,
                -30,
                28,
                20,
                0,
                -30,
                32,
                -20,
                0,
                -14,
                37,
                -20,
                0,
                0));

    move(
        "cleave",
        Motion.once(50)
            .turn("body", 16, -8, 0, 0, 22, -10, 0, 0, 26, 16, 0, 0, 34, 14, 0, 0)
            .turn("chest", 16, -14, 0, 0, 22, -18, 0, 0, 26, 30, 0, 0, 34, 28, 0, 0)
            .turn("head", 16, 14, 0, 0, 22, 18, 0, 0, 26, -24, 0, 0, 34, -20, 0, 0)
            .turn(
                "right_arm",
                7,
                -70,
                0,
                0,
                16,
                -158,
                0,
                -10,
                22,
                -170,
                0,
                -12,
                26,
                -84,
                0,
                -14,
                34,
                -80,
                0,
                -14)
            .turn(
                "left_arm",
                7,
                -60,
                0,
                0,
                16,
                -150,
                0,
                14,
                22,
                -162,
                0,
                16,
                26,
                -80,
                0,
                22,
                34,
                -76,
                0,
                22)
            .turn("sword", 16, 20, 0, 0, 22, 14, 0, 0, 26, 56, 0, 0, 34, 56, 0, 0)
            .turn("right_leg", 16, 0, 0, 0, 22, -10, 0, 0, 26, -22, 0, 0, 34, -20, 0, 0)
            .turn("right_shin", 22, 10, 0, 0, 26, 18, 0, 0, 34, 16, 0, 0)
            .turn("left_leg", 22, 6, 0, 0, 26, 20, 0, 0, 34, 18, 0, 0));

    move(
        "embers",
        Motion.once(54)
            .turn("chest", 10, 8, 0, 0, 20, -12, 0, 0, 44, -10, 0, 0)
            .turn("head", 20, -20, 0, 0, 44, -20, 0, 0)
            .turn(
                "right_arm",
                10,
                -60,
                0,
                0,
                20,
                -168,
                0,
                6,
                24,
                -172,
                0,
                0,
                30,
                -168,
                0,
                8,
                36,
                -172,
                0,
                0,
                44,
                -168,
                0,
                6)
            .turn("sword", 10, 20, 0, 0, 20, 62, 0, 0, 44, 62, 0, 0)
            .turn("left_arm", 10, -20, 0, 0, 20, -20, 0, -64, 44, -20, 0, -60)
            .turn("left_forearm", 20, -50, 0, 0, 44, -50, 0, 0));

    move(
        "plunge",
        Motion.once(56)
            .turn("body", 14, -6, 0, 0, 21, -8, 0, 0, 24, 14, 0, 0, 44, 12, 0, 0)
            .shift("body", 14, 0, 0, 0, 21, 0, 0, 0, 24, 0, -5, 0, 44, 0, -5, 0)
            .shiftBoth("leg", 21, 0, 0, 0, 24, 0, -4, 0, 44, 0, -4, 0)
            .turnBoth("leg", 21, 0, 0, 0, 24, -34, 0, 10, 44, -34, 0, 10)
            .turnBoth("shin", 21, 0, 0, 0, 24, 50, 0, 0, 44, 50, 0, 0)
            .turn("chest", 14, -10, 0, 0, 21, -12, 0, 0, 24, 18, 0, 0, 44, 16, 0, 0)
            .turn("head", 14, 10, 0, 0, 24, 6, 0, 0, 44, 0, 0, 0)
            .turn(
                "right_arm",
                7,
                -60,
                0,
                0,
                14,
                -128,
                0,
                -16,
                21,
                -134,
                0,
                -18,
                24,
                -62,
                0,
                -18,
                44,
                -60,
                0,
                -18)
            .turn(
                "left_arm",
                7,
                -60,
                0,
                0,
                14,
                -124,
                0,
                22,
                21,
                -130,
                0,
                24,
                24,
                -58,
                0,
                26,
                44,
                -56,
                0,
                26)
            .turn(
                "sword", 7, 70, 0, 0, 14, 200, 0, 0, 21, 204, 0, 0, 24, 110, 0, 0, 44, 108, 0, 0,
                56, 0, 0, 0));
  }

  private static Motion idle() {
    return Motion.loop(80)
        .turn("chest", 0, 0, 0, 0, 40, 3, 0, 0, 80, 0, 0, 0)
        .turnBoth("arm", 0, 0, 0, 0, 40, -3, 0, 3, 80, 0, 0, 0)
        .turn(
            "beard", 0, 0, 0, 3, 10, -4, 0, -3, 20, 0, 0, 3, 30, -4, 0, -3, 40, 0, 0, 3, 50, -4, 0,
            -3, 60, 0, 0, 3, 70, -4, 0, -3, 80, 0, 0, 3);
  }

  private static Motion walk() {
    return Motion.loop(20)
        .turn("right_leg", 0, -30, 0, 0, 10, 26, 0, 0, 20, -30, 0, 0)
        .turn("left_leg", 0, 26, 0, 0, 10, -30, 0, 0, 20, 26, 0, 0)
        .turn("right_shin", 0, 4, 0, 0, 10, 6, 0, 0, 15, 42, 0, 0, 20, 4, 0, 0)
        .turn("left_shin", 0, 6, 0, 0, 5, 42, 0, 0, 10, 4, 0, 0, 20, 6, 0, 0)
        .shift("body", 0, 0, -1.5F, 0, 5, 0, 0, 0, 10, 0, -1.5F, 0, 15, 0, 0, 0, 20, 0, -1.5F, 0)
        .shiftBoth("leg", 0, 0, -1.5F, 0, 5, 0, 0, 0, 10, 0, -1.5F, 0, 15, 0, 0, 0, 20, 0, -1.5F, 0)
        .turn("body", 0, 3, -4, 0, 10, 3, 4, 0, 20, 3, -4, 0)
        .turn("chest", 0, 2, 8, 0, 10, 2, -8, 0, 20, 2, 8, 0)
        .turn("right_arm", 0, 12, 0, 0, 10, -14, 0, 0, 20, 12, 0, 0)
        .turn("left_arm", 0, -28, 0, 0, 10, 24, 0, 0, 20, -28, 0, 0)
        .turn("skirt", 0, 6, 0, 0, 10, -6, 0, 0, 20, 6, 0, 0);
  }

  private static Motion death() {
    return Motion.held(50)
        .shift(
            "root", 8, 0, 0, 0, 16, 0, -14, 0, 28, 0, -14, 0, 36, 0, -17, -10, 38, 0, -16, -10, 50,
            0, -17, -10)
        .turn(
            "root", 16, 0, 0, 0, 28, 6, 0, 0, 36, 82, 0, 0, 38, 78, 0, 0, 41, 82, 0, 0, 50, 82, 0,
            0)
        .turnBoth("shin", 8, 20, 0, 0, 16, 90, 0, 0, 28, 90, 0, 0, 37, 20, 0, 0, 50, 10, 0, 0)
        .turnBoth("leg", 8, -14, 0, 0, 16, 0, 0, 0, 50, 0, 0, 0)
        .turn("chest", 8, -14, 0, 0, 16, 10, 0, 0, 26, 24, 0, 0, 37, 0, 0, 0, 50, 0, 0, 0)
        .turn("head", 8, -26, 0, 0, 16, 10, 0, 0, 26, 30, 0, 0, 37, -12, 0, 0, 50, -8, 0, 0)
        .turn(
            "right_arm",
            8,
            -20,
            0,
            30,
            20,
            10,
            0,
            6,
            28,
            -30,
            0,
            20,
            37,
            -150,
            0,
            30,
            50,
            -150,
            0,
            30)
        .turn(
            "left_arm",
            8,
            -20,
            0,
            -30,
            20,
            10,
            0,
            -6,
            28,
            -30,
            0,
            -20,
            37,
            -120,
            0,
            -40,
            50,
            -120,
            0,
            -40)
        .turn("sword", 20, 20, 0, 0, 34, 50, 0, 80, 50, 60, 0, 88);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(92, 33)
                .addBox(-8, -13, -5, 16, 14, 10)
                .texOffs(100, 72)
                .addBox(-9, -2, -6, 18, 5, 12),
            PartPose.offset(0, -5, 0));
    body.addOrReplaceChild(
        "skirt",
        CubeListBuilder.create()
            .texOffs(100, 57)
            .addBox(-6, 0, -6, 12, 11, 1)
            .texOffs(160, 72)
            .addBox(-6, 0, 5, 12, 11, 1),
        PartPose.offset(0, 3, 0));
    PartDefinition chest =
        body.addOrReplaceChild(
            "chest",
            CubeListBuilder.create().texOffs(92, 0).addBox(-12, -18, -7, 24, 19, 14),
            PartPose.offset(0, -12, 0));
    PartDefinition head =
        chest.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(208, 26).addBox(-6, -12, -7, 12, 13, 12),
            PartPose.offset(0, -17, -2));
    head.addOrReplaceChild(
        "beard",
        CubeListBuilder.create().texOffs(0, 54).addBox(-6, 0, -2, 12, 15, 4),
        PartPose.offset(0, -3, -7));
    head.addOrReplaceChild(
        "hair",
        CubeListBuilder.create().texOffs(144, 52).addBox(-6, -7, -6, 12, 8, 12),
        PartPose.offset(0, -12, -1));
    PartDefinition rightArm =
        chest.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(206, 51)
                .addBox(-9, -6, -6, 12, 9, 12)
                .texOffs(32, 54)
                .addBox(-8, 3, -4, 8, 11, 8),
            turned(-12, -14, 0, 0, 0, 6));
    PartDefinition leftArm =
        chest.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create()
                .mirror()
                .texOffs(206, 51)
                .addBox(-3, -6, -6, 12, 9, 12)
                .texOffs(32, 54)
                .addBox(0, 3, -4, 8, 11, 8),
            turned(12, -14, 0, 0, 0, -6));
    PartDefinition rightForearm =
        rightArm.addOrReplaceChild(
            "right_forearm",
            CubeListBuilder.create().texOffs(168, 0).addBox(-5, 0, -5, 10, 17, 10),
            turned(-4, 13, 0, -12, 0, -6));
    leftArm.addOrReplaceChild(
        "left_forearm",
        CubeListBuilder.create().mirror().texOffs(168, 0).addBox(-5, 0, -5, 10, 17, 10),
        turned(4, 13, 0, -12, 0, 6));
    rightForearm.addOrReplaceChild(
        "sword",
        CubeListBuilder.create()
            .texOffs(64, 57)
            .addBox(-1.5F, -1.5F, -7, 3, 3, 15)
            .texOffs(144, 33)
            .addBox(-2.5F, -8, -10, 5, 16, 3)
            .texOffs(0, 0)
            .addBox(-1, -5, -52, 2, 10, 42)
            .texOffs(2, 2)
            .addBox(-1, -3, -54, 2, 6, 2),
        turned(0, 14, 0, 28, 0, 0));
    PartDefinition rightLeg =
        root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(168, 27).addBox(-5, 0, -5, 9, 15, 10),
            PartPose.offset(-5, -4, 0));
    PartDefinition leftLeg =
        root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().mirror().texOffs(168, 27).addBox(-4, 0, -5, 9, 15, 10),
            PartPose.offset(5, -4, 0));
    rightLeg.addOrReplaceChild(
        "right_shin",
        CubeListBuilder.create().texOffs(208, 0).addBox(-6, 0, -6, 11, 14, 12),
        PartPose.offset(0, 14, 0));
    leftLeg.addOrReplaceChild(
        "left_shin",
        CubeListBuilder.create().mirror().texOffs(208, 0).addBox(-5, 0, -6, 11, 14, 12),
        PartPose.offset(0, 14, 0));
    return LayerDefinition.create(mesh, 256, 128);
  }
}
