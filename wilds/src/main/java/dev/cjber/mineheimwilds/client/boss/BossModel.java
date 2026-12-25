package dev.cjber.mineheimwilds.client.boss;

import dev.cjber.mineheimwilds.boss.Move;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

/** What the models of the five bosses share: they breathe, walk, look, strike and fall. */
@Environment(EnvType.CLIENT)
abstract class BossModel extends EntityModel<BossRenderState> {
  /** A walk is written as 20 ticks for each cycle at a full run. */
  private static final float STEP = 2;

  private final ModelPart root;
  private final ModelPart head;
  private final KeyframeAnimation idle;
  private final KeyframeAnimation walk;
  private final KeyframeAnimation death;
  private final Map<String, KeyframeAnimation> moves = new HashMap<>();

  BossModel(ModelPart root, ModelPart head, Motion idle, Motion walk, Motion death) {
    super(root);
    this.root = root;
    this.head = head;
    this.idle = idle.bake(root);
    this.walk = walk.bake(root);
    this.death = death.bake(root);
  }

  /**
   * Adds the animation of a move.
   *
   * @param name the name of the move, or that name and "_fast" for how it looks below half health
   */
  void move(String name, Motion motion) {
    moves.put(name, motion.bake(root));
  }

  @Override
  public void setupAnim(BossRenderState state) {
    super.setupAnim(state);
    if (state.deathTime > 0) {
      death.apply((long) (state.deathTime * 50), 1);
      return;
    }
    head.yRot += Mth.clamp(state.yRot, -50, 50) * Mth.DEG_TO_RAD * 0.8F;
    head.xRot += Mth.clamp(state.xRot, -30, 30) * Mth.DEG_TO_RAD * 0.8F;
    idle.apply((long) (state.ageInTicks * 50), 1);
    walk.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, STEP, 2);
    Move move = state.move;
    if (move != null) {
      KeyframeAnimation motion = moves.get(move.name());
      if (state.pace > 1) {
        motion = moves.getOrDefault(move.name() + "_fast", motion);
      }
      motion.apply(state.moveAnimation, state.ageInTicks, state.pace);
    }
  }

  /** The place of a part and its turn, in degrees. */
  static PartPose turned(float x, float y, float z, float xRot, float yRot, float zRot) {
    return PartPose.offsetAndRotation(
        x, y, z, xRot * Mth.DEG_TO_RAD, yRot * Mth.DEG_TO_RAD, zRot * Mth.DEG_TO_RAD);
  }
}
