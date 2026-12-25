package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** A white wolf as tall as its hunter, with ice on its back and a broken chain. */
@Environment(EnvType.CLIENT)
final class IsgrimModel extends BossModel {
  IsgrimModel(ModelPart root) {
    super(
        root,
        root.getChild("body").getChild("mane").getChild("collar").getChild("head"),
        idle(),
        walk(),
        death());
    move(
        "roar",
        Motion.once(40)
            .shift("body", 8, 0, -3, 4, 15, 0, -4, 5, 18, 0, 0, -4, 32, 0, 0, -3)
            .turn("body", 8, 6, 0, 0, 15, 8, 0, 0, 18, -5, 0, 0, 32, -4, 0, 0)
            .turn("mane", 15, 10, 0, 0, 18, 4, 0, 0, 32, 4, 0, 0)
            .turn(
                "head", 15, 14, 0, 0, 18, -14, 0, 0, 22, -14, 9, 5, 26, -14, -9, -5, 30, -12, 6, 0,
                34, 0, 0, 0)
            .turn("jaw", 15, -4, 0, 0, 18, 36, 0, 0, 31, 34, 0, 0, 35, 0, 0, 0)
            .turnBoth("front_leg", 8, -16, 0, 0, 15, -24, 0, 4, 18, 10, 0, 6, 32, 8, 0, 6)
            .turnBoth("ear", 15, -30, 0, 0, 32, -30, 0, 0)
            .turn("tail", 15, 30, 0, 0, 32, 34, 0, 0));

    move(
        "bite",
        Motion.once(28)
            .shift("body", 6, 0, -2, 4, 10, 0, -3, 6, 12, 0, -3, 6.5F, 15, 0, 1, -7, 19, 0, 0, -4)
            .turn("body", 10, 8, 0, 0, 12, 8, 0, 0, 15, -4, 0, 0, 19, 0, 0, 0)
            .turn("mane", 10, 8, 0, 0, 15, -8, 0, 0, 19, 0, 0, 0)
            .turn("head", 10, 6, 14, 14, 12, 4, 16, 16, 15, 4, -8, -8, 19, 14, 0, 0)
            .turn("jaw", 6, 10, 0, 0, 12, 42, 0, 0, 14, 42, 0, 0, 16, -4, 0, 0, 20, 0, 0, 0)
            .turnBoth("front_leg", 10, -22, 0, 0, 15, 26, 0, 0, 19, 14, 0, 0)
            .turnBoth("hind_leg", 10, -16, 0, 0, 15, 28, 0, 0, 19, 14, 0, 0)
            .turnBoth("ear", 10, -34, 0, 0, 16, -30, 0, 0));

    move(
        "leap",
        Motion.once(80)
            .shift("body", 7, 0, -4, 2, 14, 0, -5, 4, 17, 0, 1, -2, 24, 0, 0, 0, 80, 0, 0, 0)
            .turn(
                "body", 7, 6, 0, 0, 14, 10, 0, 0, 17, -20, 0, 0, 24, -4, 0, 0, 30, 14, 0, 0, 60, 14,
                0, 0)
            .shiftBoth(
                "front_leg", 7, 0, -4, 0, 14, 0, -4, 0, 17, 0, 3, 0, 24, 0, 0, 0, 80, 0, 0, 0)
            .shiftBoth(
                "hind_leg", 7, 0, -4, 0, 14, 0, -4, 0, 17, 0, -2, 0, 24, 0, 0, 0, 80, 0, 0, 0)
            .turnBoth(
                "front_leg",
                7,
                -40,
                0,
                0,
                14,
                -44,
                0,
                0,
                17,
                -60,
                0,
                0,
                24,
                -74,
                0,
                0,
                30,
                -44,
                0,
                0,
                60,
                -44,
                0,
                0)
            .turnBoth(
                "front_paw", 7, 74, 0, 0, 14, 78, 0, 0, 17, 40, 0, 0, 24, 10, 0, 0, 60, 6, 0, 0)
            .turnBoth(
                "hind_leg",
                7,
                -40,
                0,
                0,
                14,
                -46,
                0,
                0,
                17,
                56,
                0,
                0,
                24,
                60,
                0,
                0,
                30,
                -20,
                0,
                0,
                60,
                -20,
                0,
                0)
            .turnBoth(
                "hind_paw",
                7,
                74,
                0,
                0,
                14,
                78,
                0,
                0,
                17,
                4,
                0,
                0,
                24,
                20,
                0,
                0,
                30,
                20,
                0,
                0,
                60,
                20,
                0,
                0)
            .turn("head", 7, -6, 0, 0, 14, -12, 0, 0, 24, -4, 0, 0, 60, -4, 0, 0)
            .turn("jaw", 14, 0, 0, 0, 18, 32, 0, 0, 60, 34, 0, 0)
            .turn("tail", 14, -10, 0, 0, 18, 46, 0, 0, 60, 40, 0, 0)
            .turnBoth("ear", 14, -34, 0, 0, 60, -34, 0, 0));

    move(
        "breath",
        Motion.once(68)
            .shift("body", 10, 0, 0, 3, 17, 0, 0, 5, 20, 0, -2, -3, 58, 0, -2, -3)
            .turn("body", 17, -7, 0, 0, 20, 5, 0, 0, 58, 5, 0, 0)
            .turn("mane", 17, -12, 0, 0, 20, 4, 0, 0, 58, 4, 0, 0)
            .turn(
                "head", 10, -10, 0, 0, 17, -26, 0, 0, 20, 2, 0, 0, 28, 2, 9, 0, 38, 2, -9, 0, 48, 2,
                9, 0, 58, 2, 0, 0)
            .turn("jaw", 10, 12, 0, 0, 17, 18, 0, 0, 20, 40, 0, 0, 58, 38, 0, 0, 62, 0, 0, 0)
            .turnBoth("front_leg", 17, -8, 0, 0, 20, -6, 0, 8, 58, -6, 0, 8)
            .turnBoth("ear", 20, -24, 0, 0, 58, -24, 0, 0));

    move(
        "howl",
        Motion.once(48)
            .turn("body", 8, 5, 0, 0, 16, -8, 0, 0, 38, -8, 0, 0)
            .shift("body", 16, 0, 0, 2, 38, 0, 0, 2)
            .turn("mane", 8, 8, 0, 0, 16, -22, 0, 0, 38, -22, 0, 0)
            .turn("collar", 16, -10, 0, 0, 38, -10, 0, 0)
            .turn("head", 8, 20, 0, 0, 16, -30, 0, 0, 22, -36, 3, 0, 30, -36, -3, 0, 38, -32, 0, 0)
            .turn("jaw", 14, 0, 0, 0, 18, 20, 0, 0, 36, 16, 0, 0, 41, 0, 0, 0)
            .turnBoth("ear", 16, -40, 0, 0, 38, -40, 0, 0)
            .turn("tail", 16, 14, 0, 0, 38, 14, 0, 0));

    move(
        "land",
        Motion.once(14)
            .turn("body", 0, 14, 0, 0, 2, 16, 0, 0, 7, 6, 0, 0)
            .shift("body", 2, 0, -5, 0, 7, 0, -4, 0)
            .shiftBoth("front_leg", 2, 0, -4, 0, 7, 0, -3, 0)
            .shiftBoth("hind_leg", 2, 0, -4, 0, 7, 0, -3, 0)
            .turnBoth("front_leg", 0, -44, 0, 0, 2, -44, 0, 0, 7, -34, 0, 0)
            .turnBoth("front_paw", 0, 6, 0, 0, 2, 76, 0, 0, 7, 60, 0, 0)
            .turnBoth("hind_leg", 0, -20, 0, 0, 2, -42, 0, 0, 7, -34, 0, 0)
            .turnBoth("hind_paw", 0, 20, 0, 0, 2, 74, 0, 0, 7, 60, 0, 0)
            .turn("jaw", 0, 34, 0, 0, 4, 10, 0, 0));
  }

  private static Motion idle() {
    return Motion.loop(60)
        .shift("body", 0, 0, 0, 0, 30, 0, 0.5F, 0, 60, 0, 0, 0)
        .turn("jaw", 0, 6, 0, 0, 30, 12, 0, 0, 60, 6, 0, 0)
        .turn("tail", 0, 0, 0, 0, 15, 0, 0, 10, 45, 0, 0, -10, 60, 0, 0, 0)
        .turn("chain", 0, 0, 0, 0, 15, 4, 0, 6, 45, -4, 0, -6, 60, 0, 0, 0)
        .turnBoth("ear", 0, 0, 0, 0, 40, 0, 0, 0, 43, 18, 0, 0, 47, 0, 0, 0, 60, 0, 0, 0);
  }

  private static Motion walk() {
    return Motion.loop(20)
        .turn("right_front_leg", 0, -32, 0, 0, 10, 30, 0, 0, 20, -32, 0, 0)
        .turn("left_front_leg", 0, 30, 0, 0, 10, -32, 0, 0, 20, 30, 0, 0)
        .turn("right_hind_leg", 0, 30, 0, 0, 10, -32, 0, 0, 20, 30, 0, 0)
        .turn("left_hind_leg", 0, -32, 0, 0, 10, 30, 0, 0, 20, -32, 0, 0)
        .turn("right_front_paw", 0, 0, 0, 0, 10, 4, 0, 0, 15, 46, 0, 0, 20, 0, 0, 0)
        .turn("left_front_paw", 0, 4, 0, 0, 5, 46, 0, 0, 10, 0, 0, 0, 20, 4, 0, 0)
        .turn("right_hind_paw", 0, 4, 0, 0, 5, 40, 0, 0, 10, 0, 0, 0, 20, 4, 0, 0)
        .turn("left_hind_paw", 0, 0, 0, 0, 10, 4, 0, 0, 15, 40, 0, 0, 20, 0, 0, 0)
        .shift("body", 0, 0, 0, 0, 5, 0, 1.4F, 0, 10, 0, 0, 0, 15, 0, 1.4F, 0, 20, 0, 0, 0)
        .turn("body", 0, 0, 3, 0, 10, 0, -3, 0, 20, 0, 3, 0)
        .turn("tail", 0, 24, 0, 0, 20, 24, 0, 0)
        .turn("chain", 0, 30, 0, 0, 5, 14, 0, 0, 10, 30, 0, 0, 15, 14, 0, 0, 20, 30, 0, 0);
  }

  private static Motion death() {
    return Motion.held(50)
        .turn("mane", 6, -20, 0, 0, 16, 16, 0, 0, 34, 6, 0, 0, 50, 8, 0, 0)
        .turn("head", 6, -34, 0, 0, 16, 14, 10, 0, 34, 10, 0, 10, 50, 14, 0, 12)
        .turn("jaw", 6, 34, 0, 0, 16, 6, 0, 0, 50, 10, 0, 0)
        .turn("root", 10, 0, 0, 5, 18, 0, 0, -10, 32, 0, 0, -78, 36, 0, 0, -85, 50, 0, 0, -85)
        .shift("root", 10, 0, 0, 0, 18, 0, -4, 0, 32, 4, -15, 0, 50, 4, -15, 0)
        .turnBoth("front_leg", 12, -20, 0, 0, 22, -44, 0, 0, 34, -26, 0, 0, 50, -30, 0, 0)
        .turnBoth("front_paw", 12, 40, 0, 0, 22, 80, 0, 0, 34, 36, 0, 0, 50, 34, 0, 0)
        .turnBoth("hind_leg", 20, 10, 0, 0, 34, 26, 0, 0, 50, 22, 0, 0)
        .turn("tail", 20, 20, 0, 0, 50, -20, 0, 0);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(64, 0).addBox(-6, -7, -2, 12, 13, 19),
            PartPose.offset(0, -1, 4));
    PartDefinition mane =
        body.addOrReplaceChild(
            "mane",
            CubeListBuilder.create().texOffs(0, 0).addBox(-9, -10, -14, 18, 19, 14),
            PartPose.offset(0, 0, -1));
    PartDefinition spikes =
        body.addOrReplaceChild("spikes", CubeListBuilder.create(), PartPose.offset(0, -9, -3));
    spikes.addOrReplaceChild(
        "spike_1",
        CubeListBuilder.create().texOffs(62, 56).addBox(-1.5F, -10, -1.5F, 3, 10, 3),
        turned(0, 1, -7, -28, 0, 0));
    spikes.addOrReplaceChild(
        "spike_2",
        CubeListBuilder.create().texOffs(0, 74).addBox(-1.5F, -7, -1.5F, 3, 7, 3),
        turned(-5, 1, -5, -24, 0, -24));
    spikes.addOrReplaceChild(
        "spike_3",
        CubeListBuilder.create().texOffs(12, 74).addBox(-1.5F, -7, -1.5F, 3, 7, 3),
        turned(5, 1, -5, -24, 0, 24));
    spikes.addOrReplaceChild(
        "spike_4",
        CubeListBuilder.create().texOffs(74, 56).addBox(-1.5F, -8, -1.5F, 3, 8, 3),
        turned(0, 1, 1, -38, 0, 0));
    spikes.addOrReplaceChild(
        "spike_5",
        CubeListBuilder.create().texOffs(114, 80).addBox(-1.5F, -6, -1.5F, 3, 6, 3),
        turned(0, 3, 9, -44, 0, 0));
    PartDefinition collar =
        mane.addOrReplaceChild(
            "collar",
            CubeListBuilder.create().texOffs(26, 54).addBox(-7, -8, -3, 14, 15, 4),
            PartPose.offset(0, -1, -14));
    collar.addOrReplaceChild(
        "chain",
        CubeListBuilder.create().texOffs(118, 32).addBox(-1.5F, 0, 0, 3, 11, 0),
        PartPose.offset(0, 7, -1));
    PartDefinition head =
        collar.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(0, 33)
                .addBox(-6, -7, -9, 12, 12, 9)
                .texOffs(62, 69)
                .addBox(-3, -1, -17, 6, 4, 8),
            PartPose.offset(0, -4, -2));
    head.addOrReplaceChild(
        "jaw",
        CubeListBuilder.create()
            .texOffs(90, 69)
            .addBox(-3, 0, -8, 6, 2, 9)
            .texOffs(42, 48)
            .addBox(-2.5F, -1, -8, 5, 1, 5),
        PartPose.offset(0, 3, -8));
    head.addOrReplaceChild(
        "right_ear",
        CubeListBuilder.create().texOffs(52, 81).addBox(-2, -7, -1, 4, 7, 2),
        turned(-4, -6, -4, 0, 0, -8));
    head.addOrReplaceChild(
        "left_ear",
        CubeListBuilder.create().mirror().texOffs(52, 81).addBox(-2, -7, -1, 4, 7, 2),
        turned(4, -6, -4, 0, 0, 8));
    head.addOrReplaceChild(
        "right_cheek",
        CubeListBuilder.create().texOffs(88, 55).addBox(-3, -5, -1, 4, 11, 3),
        turned(-6, 1, -2, 0, 25, 0));
    head.addOrReplaceChild(
        "left_cheek",
        CubeListBuilder.create().mirror().texOffs(88, 55).addBox(-1, -5, -1, 4, 11, 3),
        turned(6, 1, -2, 0, -25, 0));
    body.addOrReplaceChild(
        "tail",
        CubeListBuilder.create().texOffs(64, 32).addBox(-3, 0, -3, 6, 18, 6),
        turned(0, -5, 16, 48, 0, 0));
    PartDefinition rightFrontLeg =
        root.addOrReplaceChild(
            "right_front_leg",
            CubeListBuilder.create().texOffs(0, 54).addBox(-3, -4, -3, 6, 13, 7),
            PartPose.offset(-5, 5, -8));
    PartDefinition leftFrontLeg =
        root.addOrReplaceChild(
            "left_front_leg",
            CubeListBuilder.create().mirror().texOffs(0, 54).addBox(-3, -4, -3, 6, 13, 7),
            PartPose.offset(5, 5, -8));
    rightFrontLeg.addOrReplaceChild(
        "right_front_paw",
        CubeListBuilder.create()
            .texOffs(102, 55)
            .addBox(-2, 0, -2, 4, 8, 5)
            .texOffs(26, 73)
            .addBox(-3, 7, -4, 6, 3, 7),
        PartPose.offset(0, 9, 0));
    leftFrontLeg.addOrReplaceChild(
        "left_front_paw",
        CubeListBuilder.create()
            .mirror()
            .texOffs(102, 55)
            .addBox(-2, 0, -2, 4, 8, 5)
            .texOffs(26, 73)
            .addBox(-3, 7, -4, 6, 3, 7),
        PartPose.offset(0, 9, 0));
    PartDefinition rightHindLeg =
        root.addOrReplaceChild(
            "right_hind_leg",
            CubeListBuilder.create().texOffs(88, 32).addBox(-3, -5, -5, 6, 14, 9),
            PartPose.offset(-4, 3, 16));
    PartDefinition leftHindLeg =
        root.addOrReplaceChild(
            "left_hind_leg",
            CubeListBuilder.create().mirror().texOffs(88, 32).addBox(-3, -5, -5, 6, 14, 9),
            PartPose.offset(4, 3, 16));
    rightHindLeg.addOrReplaceChild(
        "right_hind_paw",
        CubeListBuilder.create()
            .texOffs(42, 33)
            .addBox(-2, 0, -2, 4, 11, 4)
            .texOffs(90, 80)
            .addBox(-3, 10, -4, 6, 3, 6),
        PartPose.offset(0, 8, 2));
    leftHindLeg.addOrReplaceChild(
        "left_hind_paw",
        CubeListBuilder.create()
            .mirror()
            .texOffs(42, 33)
            .addBox(-2, 0, -2, 4, 11, 4)
            .texOffs(90, 80)
            .addBox(-3, 10, -4, 6, 3, 6),
        PartPose.offset(0, 8, 2));
    return LayerDefinition.create(mesh, 128, 128);
  }
}
