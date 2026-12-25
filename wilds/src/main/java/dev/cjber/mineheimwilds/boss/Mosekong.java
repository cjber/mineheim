package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The Bog King of the Swamp: heavy hands, a long leap and a foul breath, and at home in water. */
public final class Mosekong extends BossMob {
  static final Move ROAR = Move.gesture("roar", 20, 44, 10, SoundEvents.FROG_DEATH, 0.4F);
  static final Move SLAM =
      new Move("slam", 22, 40, 0, 4.6, 4, 30, 40, false, SoundEvents.HOGLIN_ANGRY, 0.5F);
  static final Move BACKHAND =
      new Move("backhand", 16, 30, 0, 3.8, 4, 24, 0, false, SoundEvents.RAVAGER_ATTACK, 0.7F);
  static final Move LEAP =
      new Move("leap", 20, 80, 5, 14, 4, 0, 120, true, SoundEvents.FROG_LONG_JUMP, 0.4F);
  static final Move SPEW =
      new Move("spew", 20, 40, 4, 32, 3, 26, 160, true, SoundEvents.FROG_AMBIENT, 0.4F);
  static final Move LAND =
      Move.gesture("land", 0, 22, 26, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.6F);

  private static final float SLAM_DAMAGE = 13;
  private static final float BACKHAND_DAMAGE = 9;
  private static final float LAND_DAMAGE = 12;
  private static final float SPEW_DAMAGE = 4;
  private static final double LEAP_HEIGHT = 8;

  public Mosekong(EntityType<Mosekong> type, Level level) {
    super(
        type,
        level,
        Boss.MOSEKONG,
        BossEvent.BossBarColor.GREEN,
        List.of(ROAR, SLAM, BACKHAND, LEAP, SPEW, LAND));
  }

  /** It walks on the bed of the water instead of floating. */
  @Override
  protected void registerGoals() {}

  @Override
  protected boolean usable(Move move, LivingEntity target) {
    return move != LEAP || canLeap(target, LEAP_HEIGHT);
  }

  @Override
  protected void act(ServerLevel level, Move move, int tick) {
    if (move == SLAM && tick == SLAM.windUp()) {
      noise(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.7F);
      dust(level, ahead(2.6), 1.6, 40);
      slam(level, ahead(2.6), 2.4, SLAM_DAMAGE, 0.8);
    } else if (move == BACKHAND && tick == BACKHAND.windUp()) {
      noise(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.6F);
      swing(level, 4.4, 80, BACKHAND_DAMAGE, 1.6);
    } else if (move == SPEW && tick == SPEW.windUp()) {
      spew(level);
    } else if (move == LEAP && tick >= LEAP.windUp() && leap(tick == LEAP.windUp())) {
      dust(level, position(), 3, 60);
      slam(level, position(), 3.6, LAND_DAMAGE, 1);
      begin(LAND);
    }
  }

  private void spew(ServerLevel level) {
    LivingEntity target = getTarget();
    if (target == null) {
      return;
    }
    noise(SoundEvents.LLAMA_SPIT, 2, 0.4F);
    Vec3 mouth = ahead(1.4).add(0, 2, 0);
    level.sendParticles(
        ParticleTypes.ITEM_SLIME, mouth.x, mouth.y, mouth.z, 16, 0.3, 0.2, 0.3, 0.1);
    int lumps = fast() ? 3 : 1;
    for (int i = 0; i < lumps; i++) {
      // The first falls on the target, the others to its left and right.
      double side = i == 0 ? 0 : i == 1 ? 5 : -5;
      Vec3 at = target.position().add(ahead().yRot((float) Math.PI / 2).scale(side));
      double ground = i == 0 ? Ground.under(target) : Ground.below(level, at.x, at.y, at.z);
      Spell.cast(level, this, Spell.Kind.BOG, new Vec3(at.x, ground, at.z), mouth, SPEW_DAMAGE);
    }
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return SoundEvents.FROG_AMBIENT;
  }

  @Override
  public float getVoicePitch() {
    return 0.4F + random.nextFloat() * 0.1F;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return SoundEvents.FROG_HURT;
  }

  @Override
  protected SoundEvent getDeathSound() {
    return SoundEvents.FROG_DEATH;
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(SoundEvents.SLIME_SQUISH, 1F, 0.5F);
  }
}
