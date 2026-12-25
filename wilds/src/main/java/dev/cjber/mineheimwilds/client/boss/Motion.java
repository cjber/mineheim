package dev.cjber.mineheimwilds.client.boss;

import java.util.function.Function;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3fc;

/**
 * Writes an animation in ticks, the clock of the server's moves. Each key is four numbers: a tick,
 * and x, y and z away from the pose of the model. Parts start and end at rest unless a key says
 * otherwise.
 */
@Environment(EnvType.CLIENT)
final class Motion {
  private final AnimationDefinition.Builder builder;
  private final int length;
  private final boolean returns;

  private Motion(int length, boolean returns) {
    this.builder = AnimationDefinition.Builder.withLength(length / 20F);
    this.length = length;
    this.returns = returns;
  }

  /** Plays once and goes back to rest. */
  static Motion once(int length) {
    return new Motion(length, true);
  }

  /** Plays once and stays as it ends. */
  static Motion held(int length) {
    return new Motion(length, false);
  }

  static Motion loop(int length) {
    Motion motion = new Motion(length, true);
    motion.builder.looping();
    return motion;
  }

  /** Turns a part, in degrees. */
  Motion turn(String part, float... keys) {
    return add(part, AnimationChannel.Targets.ROTATION, keys, 1, 1, 1);
  }

  /** Moves a part, in pixels, with y up. */
  Motion shift(String part, float... keys) {
    return add(part, AnimationChannel.Targets.POSITION, keys, 1, 1, 1);
  }

  /** Turns the right part as written and the left one as its mirror image. */
  Motion turnBoth(String part, float... keys) {
    turn("right_" + part, keys);
    return add("left_" + part, AnimationChannel.Targets.ROTATION, keys, 1, -1, -1);
  }

  /** Moves the right part as written and the left one as its mirror image. */
  Motion shiftBoth(String part, float... keys) {
    shift("right_" + part, keys);
    return add("left_" + part, AnimationChannel.Targets.POSITION, keys, -1, 1, 1);
  }

  KeyframeAnimation bake(ModelPart root) {
    return builder.build().bake(root);
  }

  private Motion add(
      String part, AnimationChannel.Target target, float[] keys, int x, int y, int z) {
    boolean turns = target == AnimationChannel.Targets.ROTATION;
    Function<float[], Vector3fc> vector =
        turns
            ? v -> KeyframeAnimations.degreeVec(v[0], v[1], v[2])
            : v -> KeyframeAnimations.posVec(v[0], v[1], v[2]);
    int count = keys.length / 4;
    boolean first = keys[0] > 0;
    boolean last = returns && keys[(count - 1) * 4] < length;
    Keyframe[] frames = new Keyframe[count + (first ? 1 : 0) + (last ? 1 : 0)];
    int at = 0;
    if (first) {
      frames[at++] = frame(0, vector.apply(new float[3]));
    }
    for (int i = 0; i < keys.length; i += 4) {
      float[] value = {keys[i + 1] * x, keys[i + 2] * y, keys[i + 3] * z};
      frames[at++] = frame(keys[i], vector.apply(value));
    }
    if (last) {
      frames[at] = frame(length, vector.apply(new float[3]));
    }
    builder.addAnimation(part, new AnimationChannel(target, frames));
    return this;
  }

  private static Keyframe frame(float tick, Vector3fc value) {
    return new Keyframe(tick / 20, value, AnimationChannel.Interpolations.CATMULLROM);
  }
}
