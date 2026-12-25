package dev.cjber.mineheimwilds.boss;

import net.minecraft.sounds.SoundEvent;

/**
 * One attack or gesture of a boss. The times are ticks at the calm pace, and the client's animation
 * of the same name follows them.
 *
 * @param windUp the tick of the first strike: the warning the player gets
 * @param near the closest distance to the target it is used from
 * @param far the furthest distance to the target it is used from
 * @param weight how often it is chosen, or 0 when only other moves lead to it
 * @param rest the pause after it, when the player can strike back
 * @param cooldown how long until it can be chosen again
 * @param reaches whether it can hit a target the boss cannot walk to
 */
public record Move(
    String name,
    int windUp,
    int length,
    double near,
    double far,
    int weight,
    int rest,
    int cooldown,
    boolean reaches,
    SoundEvent cue,
    float pitch) {

  /** A move that only follows from another, or from the course of the fight. */
  static Move gesture(String name, int windUp, int length, int rest, SoundEvent cue, float pitch) {
    return new Move(name, windUp, length, 0, 0, 0, rest, 0, false, cue, pitch);
  }
}
