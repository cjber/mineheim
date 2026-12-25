package dev.cjber.mineheimwilds.client.boss;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** An old tree that pulled up its roots and walks. */
@Environment(EnvType.CLIENT)
final class RotvidModel extends BossModel {
  RotvidModel(ModelPart root) {
    super(root, root.getChild("body").getChild("chest"), idle(), walk(), death());
    move(
        "roar",
        Motion.once(44)
            .turn(
                "chest", 8, 14, 0, 0, 15, -16, 0, 0, 20, 14, 0, 0, 24, 16, 6, 0, 28, 15, -6, 0, 32,
                14, 5, 0, 36, 10, 0, 0)
            .turnBoth("arm", 8, -20, 0, -4, 15, -30, 0, 70, 20, 26, 0, 60, 34, 22, 0, 54)
            .turnBoth("forearm", 15, -60, 0, 0, 20, -30, 0, 0, 34, -30, 0, 0)
            .turn("beard", 15, 10, 0, 0, 20, -34, 0, 0, 26, -20, 0, 6, 32, -26, 0, -6, 38, -8, 0, 0)
            .turn(
                "crown", 20, 0, 0, 0, 23, 0, 4, 5, 26, 0, -4, -5, 29, 0, 4, 5, 32, 0, -4, -5, 36, 0,
                0, 0, 44, 0, 0, 0));

    move(
        "swipe",
        Motion.once(34)
            .turn("chest", 7, 4, 24, 0, 13, 6, 46, 0, 15, 6, 48, 0, 18, 10, -34, 0, 22, 8, -48, 0)
            .turn(
                "right_arm",
                7,
                -40,
                0,
                40,
                13,
                -64,
                0,
                74,
                15,
                -64,
                0,
                76,
                18,
                -78,
                0,
                20,
                22,
                -70,
                0,
                -6)
            .turn("right_forearm", 13, -30, 0, 0, 18, 6, 0, 0, 22, -20, 0, 0)
            .turn("left_arm", 13, 20, 0, -10, 18, -20, 0, -20, 22, 10, 0, -24)
            .turn("beard", 13, 0, 0, 10, 18, 0, 0, -20, 24, 0, 0, -8));

    move(
        "slam",
        Motion.once(44)
            .turn("body", 14, -6, 0, 0, 20, -8, 0, 0, 24, 16, 0, 0, 32, 16, 0, 0)
            .turn("chest", 14, -12, 0, 0, 20, -16, 0, 0, 24, 34, 0, 0, 32, 32, 0, 0)
            .turnBoth(
                "arm", 6, -60, 0, 10, 14, -160, 0, 4, 20, -172, 0, 2, 24, -84, 0, -6, 32, -82, 0,
                -6)
            .turnBoth("forearm", 14, -34, 0, 0, 20, -44, 0, 0, 24, 4, 0, 0, 32, 4, 0, 0)
            .turn("beard", 14, 14, 0, 0, 24, -50, 0, 0, 30, -34, 0, 0));

    move(
        "roots",
        Motion.once(60)
            .turn("body", 10, 8, 0, 0, 16, 14, 0, 0, 50, 14, 0, 0)
            .turn(
                "chest", 7, -14, 0, 0, 16, 40, 0, 0, 24, 36, 3, 0, 32, 40, -3, 0, 40, 36, 3, 0, 50,
                38, 0, 0)
            .shift("body", 16, 0, -3, 0, 50, 0, -3, 0)
            .turnBoth(
                "arm", 7, -120, 0, 24, 16, -56, 0, 10, 24, -50, 0, 12, 32, -56, 0, 10, 40, -50, 0,
                12, 50, -54, 0, 10)
            .turnBoth("forearm", 7, -40, 0, 0, 16, 12, 0, 0, 50, 12, 0, 0)
            .turn("beard", 16, -46, 0, 0, 50, -40, 0, 0));

    move(
        "call",
        Motion.once(44)
            .turn("chest", 10, 12, 0, 0, 20, -14, 0, 0, 34, -12, 0, 0)
            .turnBoth("arm", 10, -20, 0, 10, 20, -30, 0, 122, 26, -30, 0, 130, 34, -30, 0, 122)
            .turnBoth("forearm", 20, -20, 0, 34, 34, -20, 0, 34)
            .turnBoth("fingers", 20, -24, 0, 0, 24, 14, 0, 0, 28, -24, 0, 0, 34, 0, 0, 0)
            .turn(
                "crown", 18, 0, 0, 0, 21, 0, 5, 6, 24, 0, -5, -6, 27, 0, 5, 6, 30, 0, -5, -6, 33, 0,
                0, 0, 44, 0, 0, 0)
            .turnBoth("bough", 20, 0, 0, 8, 24, 0, 0, -8, 28, 0, 0, 8, 34, 0, 0, 0));
  }

  private static Motion idle() {
    return Motion.loop(100)
        .turn("chest", 0, 0, 0, 0, 50, 3, 0, 1, 100, 0, 0, 0)
        .turn("beard", 0, 0, 0, 0, 25, -3, 0, 2, 75, -2, 0, -2, 100, 0, 0, 0)
        .turn("crown", 0, 0, 0, 0, 25, 0, 0, 2, 75, 0, 0, -2, 100, 0, 0, 0)
        .turnBoth("arm", 0, 0, 0, 0, 50, 3, 0, 4, 100, 0, 0, 0)
        .turnBoth("forearm", 0, 0, 0, 0, 40, -5, 0, 0, 100, 0, 0, 0)
        .turnBoth("bough", 0, 0, 0, 0, 30, 0, 0, 2, 70, 0, 0, -2, 100, 0, 0, 0);
  }

  private static Motion walk() {
    return Motion.loop(20)
        .turn("right_leg", 0, -26, 0, 0, 10, 24, 0, 0, 20, -26, 0, 0)
        .turn("left_leg", 0, 24, 0, 0, 10, -26, 0, 0, 20, 24, 0, 0)
        .shift("right_leg", 0, 0, 0, 0, 10, 0, 0, 0, 15, 0, 3, 0, 20, 0, 0, 0)
        .shift("left_leg", 0, 0, 0, 0, 5, 0, 3, 0, 10, 0, 0, 0, 20, 0, 0, 0)
        .turn("body", 0, 2, -5, 0, 5, 2, 0, 5, 10, 2, 5, 0, 15, 2, 0, -5, 20, 2, -5, 0)
        .turn("chest", 0, 3, 8, 0, 10, 3, -8, 0, 20, 3, 8, 0)
        .turn("right_arm", 0, 22, 0, 0, 10, -26, 0, 0, 20, 22, 0, 0)
        .turn("left_arm", 0, -26, 0, 0, 10, 22, 0, 0, 20, -26, 0, 0)
        .turn("beard", 0, 4, 0, 4, 10, 4, 0, -4, 20, 4, 0, 4);
  }

  private static Motion death() {
    return Motion.held(50)
        .turn(
            "root", 8, 6, 0, 0, 16, -8, 0, 0, 28, -50, 0, 0, 34, -89, 0, 0, 37, -84, 0, 0, 40, -89,
            0, 0, 50, -89, 0, 0)
        .shift(
            "root", 16, 0, 0, 3, 28, 0, -8, 18, 34, 0, -14, 24, 37, 0, -13, 24, 40, 0, -14, 24, 50,
            0, -14, 24)
        .turnBoth(
            "arm", 8, -20, 0, 10, 18, -120, 0, 40, 30, -150, 0, 50, 36, 0, 0, 60, 50, 8, 0, 56)
        .turnBoth("forearm", 18, -30, 0, 0, 36, 0, 0, 0, 50, 0, 0, 0)
        .turn("chest", 8, 12, 0, 0, 20, -8, 0, 0, 36, 0, 0, 0, 50, 0, 0, 0)
        .turn("beard", 20, 20, 0, 0, 34, -70, 0, 0, 50, 0, 0, 0);
  }

  static LayerDefinition createLayer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition body =
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(0, 37).addBox(-8, -22, -6, 16, 22, 13),
            PartPose.offset(0, 8, 0));
    PartDefinition chest =
        body.addOrReplaceChild(
            "chest",
            CubeListBuilder.create().texOffs(0, 0).addBox(-10, -20, -8, 20, 21, 16),
            PartPose.offset(0, -20, 0));
    chest.addOrReplaceChild(
        "brow",
        CubeListBuilder.create()
            .texOffs(76, 108)
            .addBox(-9, -3, -3, 18, 4, 4)
            .texOffs(58, 60)
            .addBox(-2, 1, -4, 4, 7, 4),
        PartPose.offset(0, -14, -8));
    chest.addOrReplaceChild(
        "beard",
        CubeListBuilder.create().texOffs(88, 87).addBox(-7, 0, -3, 14, 17, 4),
        PartPose.offset(0, -3, -8));
    chest.addOrReplaceChild(
        "crown",
        CubeListBuilder.create()
            .texOffs(0, 72)
            .addBox(-12, -9, -10, 24, 10, 20)
            .texOffs(0, 102)
            .addBox(-7, -16, -8, 14, 7, 14),
        PartPose.offset(0, -19, 0));
    PartDefinition rightBough =
        chest.addOrReplaceChild(
            "right_bough",
            CubeListBuilder.create().texOffs(110, 0).addBox(-2, -20, -2, 4, 20, 4),
            turned(-7, -18, 1, 0, 0, -38));
    PartDefinition leftBough =
        chest.addOrReplaceChild(
            "left_bough",
            CubeListBuilder.create().mirror().texOffs(110, 0).addBox(-2, -20, -2, 4, 20, 4),
            turned(7, -18, 1, 0, 0, 38));
    rightBough.addOrReplaceChild(
        "right_twig",
        CubeListBuilder.create().texOffs(58, 37).addBox(-1, -10, -1, 2, 10, 2),
        turned(0, -11, 0, 0, 0, 50));
    leftBough.addOrReplaceChild(
        "left_twig",
        CubeListBuilder.create().mirror().texOffs(58, 37).addBox(-1, -10, -1, 2, 10, 2),
        turned(0, -11, 0, 0, 0, -50));
    PartDefinition rightArm =
        chest.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(72, 31).addBox(-6, -3, -3, 6, 22, 7),
            turned(-10, -15, 0, 0, 0, 6));
    PartDefinition leftArm =
        chest.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().mirror().texOffs(72, 31).addBox(0, -3, -3, 6, 22, 7),
            turned(10, -15, 0, 0, 0, -6));
    PartDefinition rightForearm =
        rightArm.addOrReplaceChild(
            "right_forearm",
            CubeListBuilder.create().texOffs(72, 0).addBox(-5, 0, -5, 9, 21, 10),
            turned(-3, 17, 0, -10, 0, -4));
    PartDefinition leftForearm =
        leftArm.addOrReplaceChild(
            "left_forearm",
            CubeListBuilder.create().mirror().texOffs(72, 0).addBox(-4, 0, -5, 9, 21, 10),
            turned(3, 17, 0, -10, 0, 4));
    rightForearm.addOrReplaceChild(
        "right_fingers",
        CubeListBuilder.create()
            .texOffs(58, 49)
            .addBox(-5, 0, -5, 3, 6, 3)
            .texOffs(56, 111)
            .addBox(1, 0, -5, 3, 5, 3)
            .texOffs(74, 60)
            .addBox(-2, 0, 2, 3, 6, 3),
        PartPose.offset(0, 20, 0));
    leftForearm.addOrReplaceChild(
        "left_fingers",
        CubeListBuilder.create()
            .mirror()
            .texOffs(58, 49)
            .addBox(2, 0, -5, 3, 6, 3)
            .texOffs(56, 111)
            .addBox(-4, 0, -5, 3, 5, 3)
            .texOffs(74, 60)
            .addBox(-1, 0, 2, 3, 6, 3),
        PartPose.offset(0, 20, 0));
    PartDefinition rightLeg =
        root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(88, 60).addBox(-4, -1, -4, 8, 18, 9),
            PartPose.offset(-5, 7, 0));
    PartDefinition leftLeg =
        root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().mirror().texOffs(88, 60).addBox(-4, -1, -4, 8, 18, 9),
            PartPose.offset(5, 7, 0));
    rightLeg.addOrReplaceChild(
        "right_roots",
        CubeListBuilder.create()
            .texOffs(98, 31)
            .addBox(-7, 0, -9, 5, 4, 8)
            .texOffs(56, 102)
            .addBox(1, 1, -8, 4, 3, 6)
            .texOffs(98, 43)
            .addBox(-3, 0, 4, 5, 4, 7),
        PartPose.offset(0, 13, 0));
    leftLeg.addOrReplaceChild(
        "left_roots",
        CubeListBuilder.create()
            .mirror()
            .texOffs(98, 31)
            .addBox(2, 0, -9, 5, 4, 8)
            .texOffs(56, 102)
            .addBox(-5, 1, -8, 4, 3, 6)
            .texOffs(98, 43)
            .addBox(-2, 0, 4, 5, 4, 7),
        PartPose.offset(0, 13, 0));
    return LayerDefinition.create(mesh, 128, 128);
  }
}
