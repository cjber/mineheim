package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** An old stag, taller than a horse, with runes in its antlers. */
@Environment(EnvType.CLIENT)
final class SkovhornModel extends BossModel {
  SkovhornModel(ModelPart root) {
    super(root, root.getChild("body").getChild("neck").getChild("head"), idle(), walk(), death());
    move(
        "roar",
        Motion.once(40)
            .turn("body", 6, 4, 0, 0, 14, -32, 0, 0, 20, -34, 0, 0, 26, -30, 0, 0, 33, 4, 0, 0)
            .shift("body", 6, 0, -1, 0, 14, 0, 5, 4.3F, 20, 0, 5, 4.5F, 26, 0, 5, 4, 33, 0, -1, 0)
            .shiftBoth(
                "front_leg",
                6,
                0,
                0,
                0,
                14,
                0,
                11.6F,
                1.6F,
                20,
                0,
                12,
                1.6F,
                26,
                0,
                11,
                1.4F,
                33,
                0,
                0,
                0)
            .turn(
                "right_front_leg",
                6,
                0,
                0,
                0,
                14,
                -55,
                0,
                0,
                20,
                -30,
                0,
                0,
                26,
                -60,
                0,
                0,
                33,
                0,
                0,
                0)
            .turn(
                "left_front_leg",
                6,
                0,
                0,
                0,
                14,
                -30,
                0,
                0,
                20,
                -60,
                0,
                0,
                26,
                -35,
                0,
                0,
                33,
                0,
                0,
                0)
            .turnBoth(
                "front_shin", 6, 0, 0, 0, 14, 80, 0, 0, 20, 60, 0, 0, 26, 80, 0, 0, 33, 0, 0, 0)
            .turn("neck", 6, 12, 0, 0, 16, -10, 0, 0, 26, -10, 0, 0, 33, 10, 0, 0)
            .turn("head", 6, 6, 0, 0, 16, -25, 8, 0, 21, -30, -8, 0, 26, -25, 6, 0, 33, 0, 0, 0));

    move(
        "gore",
        Motion.once(30)
            .turn(
                "neck", 5, 30, 8, 0, 11, 52, 16, 0, 13, 54, 16, 0, 16, -14, -14, 0, 20, -20, -8, 0)
            .turn("head", 11, 14, 0, 12, 13, 16, 0, 14, 16, -10, 0, -10, 20, -12, 0, 0)
            .shift("body", 11, 0, -1.5F, 4, 13, 0, -1.5F, 4.5F, 16, 0, 0, -5, 21, 0, 0, -3)
            .turn("body", 11, 7, 0, 0, 13, 7, 0, 0, 16, -9, 0, 0, 21, -4, 0, 0)
            .turnBoth("front_leg", 11, -14, 0, 0, 16, 14, 0, 0, 21, 8, 0, 0)
            .turnBoth("hind_leg", 11, -10, 0, 0, 16, 16, 0, 0, 21, 8, 0, 0));

    move(
        "charge",
        Motion.once(56)
            .turn("neck", 6, 30, 0, 0, 12, 48, 0, 0, 24, 50, 0, 0, 50, 48, 0, 0)
            .turn("head", 6, 4, 0, 0, 12, 14, 0, 0, 24, 18, 0, 0, 50, 18, 0, 0)
            .shift("body", 12, 0, -1, 3, 22, 0, -1.5F, 4, 26, 0, 0, -3, 50, 0, 0, -2)
            .turn("body", 12, 5, 0, 0, 22, 6, 0, 0, 26, 3, 0, 0, 50, 3, 0, 0)
            .turn(
                "right_front_leg",
                2,
                -40,
                0,
                0,
                7,
                24,
                0,
                0,
                12,
                -40,
                0,
                0,
                17,
                24,
                0,
                0,
                21,
                0,
                0,
                0,
                56,
                0,
                0,
                0)
            .turn(
                "right_front_shin",
                2,
                60,
                0,
                0,
                7,
                0,
                0,
                0,
                12,
                60,
                0,
                0,
                17,
                0,
                0,
                0,
                21,
                0,
                0,
                0,
                56,
                0,
                0,
                0));

    move(
        "stomp",
        Motion.once(44)
            .turn("body", 5, 5, 0, 0, 13, -34, 0, 0, 18, -36, 0, 0, 22, 7, 0, 0, 28, 3, 0, 0)
            .shift(
                "body", 5, 0, -1, 0, 13, 0, 5, 4.5F, 18, 0, 5.3F, 4.6F, 22, 0, -2, -1, 28, 0, -1, 0)
            .shiftBoth(
                "front_leg", 5, 0, 0, 0, 13, 0, 12, 1.6F, 18, 0, 13, 1.6F, 22, 0, 0, 0, 44, 0, 0, 0)
            .turnBoth(
                "front_leg", 5, 0, 0, 0, 13, -60, 0, 0, 18, -72, 0, 0, 22, -6, 0, 0, 30, 0, 0, 0)
            .turnBoth(
                "front_shin", 5, 0, 0, 0, 13, 95, 0, 0, 18, 100, 0, 0, 22, 0, 0, 0, 44, 0, 0, 0)
            .turn("neck", 5, 10, 0, 0, 13, 6, 0, 0, 18, -4, 0, 0, 22, 30, 0, 0, 30, 14, 0, 0)
            .turn("head", 13, 10, 0, 0, 22, 14, 0, 0, 30, 4, 0, 0));

    move(
        "bolt",
        Motion.once(36)
            .turn("neck", 6, 12, 0, 0, 14, -34, 0, 0, 20, -38, 0, 0, 28, -34, 0, 0)
            .turn(
                "head", 6, 8, 0, 0, 14, -34, 10, 0, 17, -36, -10, 0, 20, -38, 10, 0, 24, -36, -6, 0,
                28, -30, 0, 0)
            .turn("body", 6, 3, 0, 0, 14, -7, 0, 0, 28, -7, 0, 0)
            .shift("body", 14, 0, 1, 1, 28, 0, 1, 1));

    move(
        "dazed",
        Motion.once(48)
            .turn(
                "neck", 0, 50, 0, 0, 3, 20, 0, 0, 10, 46, 10, 0, 20, 44, -12, 0, 30, 46, 10, 0, 40,
                34, -4, 0)
            .turn(
                "head", 0, 18, 0, 0, 3, -30, 0, 0, 10, 0, 16, 14, 20, 0, -16, -14, 30, 0, 12, 10,
                40, 0, -4, 0)
            .shift("body", 0, 0, 0, -2, 3, 0, 0, 5, 10, 0, -2, 1, 38, 0, -2, 0)
            .turn("body", 3, -6, 0, 0, 10, 5, 0, 4, 20, 5, 0, -4, 30, 5, 0, 3, 40, 2, 0, 0)
            .turnBoth("front_leg", 3, 0, 0, 0, 10, -8, 0, 12, 38, -8, 0, 12));
  }

  private static Motion idle() {
    return Motion.loop(80)
        .turn("neck", 0, 0, 0, 0, 40, 4, 0, 0, 80, 0, 0, 0)
        .turn("head", 0, 0, 0, 0, 30, -3, 4, 0, 60, -2, -4, 0, 80, 0, 0, 0)
        .shift("body", 0, 0, 0, 0, 40, 0, 0.4F, 0, 80, 0, 0, 0)
        .turn("tail", 0, 0, 0, 0, 10, 0, 0, 12, 20, 0, 0, -12, 30, 0, 0, 0, 80, 0, 0, 0)
        .turn("right_ear", 0, 0, 0, 0, 44, 0, 0, 0, 48, 0, -20, 22, 52, 0, 0, 0, 80, 0, 0, 0)
        .turn("left_ear", 0, 0, 0, 0, 58, 0, 0, 0, 62, 0, 20, -22, 66, 0, 0, 0, 80, 0, 0, 0);
  }

  private static Motion walk() {
    return Motion.loop(20)
        .turn("right_front_leg", 0, -26, 0, 0, 10, 24, 0, 0, 20, -26, 0, 0)
        .turn("left_front_leg", 0, 24, 0, 0, 10, -26, 0, 0, 20, 24, 0, 0)
        .turn("right_hind_leg", 0, 24, 0, 0, 10, -26, 0, 0, 20, 24, 0, 0)
        .turn("left_hind_leg", 0, -26, 0, 0, 10, 24, 0, 0, 20, -26, 0, 0)
        .turn("right_front_shin", 0, 0, 0, 0, 10, 4, 0, 0, 15, 50, 0, 0, 20, 0, 0, 0)
        .turn("left_front_shin", 0, 4, 0, 0, 5, 50, 0, 0, 10, 0, 0, 0, 20, 4, 0, 0)
        .turn("right_hind_shin", 0, 4, 0, 0, 5, 42, 0, 0, 10, 0, 0, 0, 20, 4, 0, 0)
        .turn("left_hind_shin", 0, 0, 0, 0, 10, 4, 0, 0, 15, 42, 0, 0, 20, 0, 0, 0)
        .shift("body", 0, 0, 0, 0, 5, 0, 1, 0, 10, 0, 0, 0, 15, 0, 1, 0, 20, 0, 0, 0)
        .turn("body", 0, 0, 0, 1.5F, 10, 0, 0, -1.5F, 20, 0, 0, 1.5F)
        .turn("neck", 0, 0, 0, 0, 5, 5, 0, 0, 10, 0, 0, 0, 15, 5, 0, 0, 20, 0, 0, 0);
  }

  private static Motion death() {
    return Motion.held(50)
        .turn("neck", 6, -30, 0, 0, 16, 20, 12, 0, 34, 30, 0, 14, 50, 34, 0, 18)
        .turn("head", 6, -20, 0, 0, 34, 10, 0, 10, 50, 10, 0, 14)
        .turn("root", 10, 0, 0, -6, 18, 0, 0, 10, 32, 0, 0, 78, 36, 0, 0, 84, 50, 0, 0, 84)
        .shift("root", 10, 0, 0, 0, 18, 0, -4, 0, 32, -4, -15, 0, 50, -4, -16, 0)
        .turnBoth("front_leg", 12, -20, 0, 0, 22, -50, 0, 0, 34, -30, 0, 0, 50, -34, 0, 0)
        .turnBoth("front_shin", 12, 40, 0, 0, 22, 95, 0, 0, 34, 50, 0, 0, 50, 44, 0, 0)
        .turnBoth("hind_leg", 20, 10, 0, 0, 34, 24, 0, 0, 50, 20, 0, 0)
        .turnBoth("hind_shin", 20, 20, 0, 0, 34, 24, 0, 0, 50, 30, 0, 0);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(0, 0)
                .addBox(-7, -8, -8, 14, 15, 24)
                .texOffs(54, 68)
                .addBox(-5, -9, 1, 10, 1, 13),
            PartPose.offset(0, -2, 0));
    body.addOrReplaceChild(
        "mane",
        CubeListBuilder.create().texOffs(0, 39).addBox(-8, -10, -7, 16, 19, 11),
        PartPose.offset(0, -1, -8));
    body.addOrReplaceChild(
        "tail",
        CubeListBuilder.create().texOffs(114, 46).addBox(-2, 0, -1, 4, 8, 3),
        turned(0, -6, 16, 25, 0, 0));
    PartDefinition neck =
        body.addOrReplaceChild(
            "neck",
            CubeListBuilder.create().texOffs(76, 0).addBox(-4, -15, -5, 8, 18, 9),
            turned(0, -4, -12, 30, 0, 0));
    PartDefinition head =
        neck.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(54, 50)
                .addBox(-4, -7, -8, 8, 8, 10)
                .texOffs(100, 63)
                .addBox(-3, -3, -15, 6, 5, 7),
            turned(0, -12, -1, -30, 0, 0));
    head.addOrReplaceChild(
        "beard",
        CubeListBuilder.create().texOffs(54, 39).addBox(-2, 0, -4, 4, 6, 5),
        PartPose.offset(0, 1, -8));
    head.addOrReplaceChild(
        "right_ear",
        CubeListBuilder.create().texOffs(114, 57).addBox(-6, -2, 0, 6, 3, 1),
        turned(-4, -5, 0, 0, 0, -25));
    head.addOrReplaceChild(
        "left_ear",
        CubeListBuilder.create().mirror().texOffs(114, 57).addBox(0, -2, 0, 6, 3, 1),
        turned(4, -5, 0, 0, 0, 25));
    PartDefinition rightAntler =
        head.addOrReplaceChild(
            "right_antler",
            CubeListBuilder.create().texOffs(102, 46).addBox(-1, -14, -2, 3, 14, 3),
            turned(-2, -6, -2, -8, 0, -58));
    PartDefinition leftAntler =
        head.addOrReplaceChild(
            "left_antler",
            CubeListBuilder.create().mirror().texOffs(102, 46).addBox(-2, -14, -2, 3, 14, 3),
            turned(2, -6, -2, -8, 0, 58));
    rightAntler.addOrReplaceChild(
        "right_brow_tine",
        CubeListBuilder.create().texOffs(12, 69).addBox(-1, -8, -1, 2, 8, 2),
        turned(0, -4, -2, 60, 0, 0));
    leftAntler.addOrReplaceChild(
        "left_brow_tine",
        CubeListBuilder.create().mirror().texOffs(12, 69).addBox(-1, -8, -1, 2, 8, 2),
        turned(0, -4, -2, 60, 0, 0));
    PartDefinition rightBeam =
        rightAntler.addOrReplaceChild(
            "right_beam",
            CubeListBuilder.create().texOffs(110, 0).addBox(-1, -15, -1, 3, 16, 3),
            turned(0, -13, -1, -6, 0, 62));
    PartDefinition leftBeam =
        leftAntler.addOrReplaceChild(
            "left_beam",
            CubeListBuilder.create().mirror().texOffs(110, 0).addBox(-2, -15, -1, 3, 16, 3),
            turned(0, -13, -1, -6, 0, -62));
    rightBeam.addOrReplaceChild(
        "right_low_tine",
        CubeListBuilder.create().texOffs(20, 69).addBox(-1, -8, 0, 2, 8, 2),
        turned(0, -4, 0, 0, 0, -55));
    leftBeam.addOrReplaceChild(
        "left_low_tine",
        CubeListBuilder.create().mirror().texOffs(20, 69).addBox(-1, -8, 0, 2, 8, 2),
        turned(0, -4, 0, 0, 0, 55));
    rightBeam.addOrReplaceChild(
        "right_high_tine",
        CubeListBuilder.create().texOffs(28, 69).addBox(-1, -7, 0, 2, 7, 2),
        turned(0, -10, 0, 0, 0, -45));
    leftBeam.addOrReplaceChild(
        "left_high_tine",
        CubeListBuilder.create().mirror().texOffs(28, 69).addBox(-1, -7, 0, 2, 7, 2),
        turned(0, -10, 0, 0, 0, 45));
    rightBeam.addOrReplaceChild(
        "right_inner_tine",
        CubeListBuilder.create().texOffs(110, 19).addBox(-1, -6, 0, 2, 6, 2),
        turned(1, -11, 0, 0, 0, 42));
    leftBeam.addOrReplaceChild(
        "left_inner_tine",
        CubeListBuilder.create().mirror().texOffs(110, 19).addBox(-1, -6, 0, 2, 6, 2),
        turned(-1, -11, 0, 0, 0, -42));
    PartDefinition rightFrontLeg =
        root.addOrReplaceChild(
            "right_front_leg",
            CubeListBuilder.create().texOffs(102, 27).addBox(-3, -4, -3, 5, 13, 6),
            PartPose.offset(-4, 6, -10));
    PartDefinition leftFrontLeg =
        root.addOrReplaceChild(
            "left_front_leg",
            CubeListBuilder.create().mirror().texOffs(102, 27).addBox(-2, -4, -3, 5, 13, 6),
            PartPose.offset(4, 6, -10));
    rightFrontLeg.addOrReplaceChild(
        "right_front_shin",
        CubeListBuilder.create()
            .texOffs(0, 69)
            .addBox(-2, 0, -2, 3, 7, 3)
            .texOffs(100, 75)
            .addBox(-3, 6, -3, 5, 3, 5),
        PartPose.offset(0, 9, 0));
    leftFrontLeg.addOrReplaceChild(
        "left_front_shin",
        CubeListBuilder.create()
            .mirror()
            .texOffs(0, 69)
            .addBox(-1, 0, -2, 3, 7, 3)
            .texOffs(100, 75)
            .addBox(-2, 6, -3, 5, 3, 5),
        PartPose.offset(0, 9, 0));
    PartDefinition rightHindLeg =
        root.addOrReplaceChild(
            "right_hind_leg",
            CubeListBuilder.create().texOffs(76, 27).addBox(-3, -6, -4, 5, 15, 8),
            PartPose.offset(-4, 5, 11));
    PartDefinition leftHindLeg =
        root.addOrReplaceChild(
            "left_hind_leg",
            CubeListBuilder.create().mirror().texOffs(76, 27).addBox(-2, -6, -4, 5, 15, 8),
            PartPose.offset(4, 5, 11));
    rightHindLeg.addOrReplaceChild(
        "right_hind_shin",
        CubeListBuilder.create()
            .texOffs(90, 50)
            .addBox(-2, 0, -2, 3, 8, 3)
            .texOffs(28, 78)
            .addBox(-3, 7, -3, 5, 3, 5),
        PartPose.offset(0, 9, 2));
    leftHindLeg.addOrReplaceChild(
        "left_hind_shin",
        CubeListBuilder.create()
            .mirror()
            .texOffs(90, 50)
            .addBox(-1, 0, -2, 3, 8, 3)
            .texOffs(28, 78)
            .addBox(-2, 7, -3, 5, 3, 5),
        PartPose.offset(0, 9, 2));
    return LayerDefinition.create(mesh, 128, 128);
  }
}
