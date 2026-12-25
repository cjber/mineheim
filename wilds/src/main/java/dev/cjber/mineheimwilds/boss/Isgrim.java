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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The Great Wolf of the Mountains: quick, and seldom alone. */
public final class Isgrim extends BossMob {
  private static final WolfSoundVariant.WolfSoundSet VOICE =
      SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.BIG).adultSounds();

  static final Move ROAR = Move.gesture("roar", 18, 40, 6, SoundEvents.RAVAGER_ROAR, 1.5F);
  static final Move BITE =
      new Move("bite", 15, 28, 0, 3.4, 5, 20, 0, false, VOICE.growlSound().value(), 0.6F);
  static final Move LEAP =
      new Move("leap", 16, 80, 4.5, 16, 5, 0, 50, true, VOICE.growlSound().value(), 0.45F);
  static final Move BREATH =
      new Move("breath", 20, 68, 0, 7, 3, 26, 180, false, SoundEvents.BREEZE_INHALE, 0.5F);
  static final Move HOWL =
      new Move("howl", 26, 48, 0, 40, 2, 20, 500, true, VOICE.whineSound().value(), 0.45F);
  static final Move LAND = Move.gesture("land", 0, 14, 18, SoundEvents.MACE_SMASH_GROUND, 0.9F);

  private static final float BITE_DAMAGE = 10;
  private static final float LEAP_DAMAGE = 12;
  private static final float BREATH_DAMAGE = 4;
  private static final double BREATH_REACH = 8;
  private static final double BREATH_DEGREES = 20;
  private static final double LEAP_HEIGHT = 12;
  private static final int MOST_WOLVES = 4;

  private int circling = 1;

  public Isgrim(EntityType<Isgrim> type, Level level) {
    super(
        type,
        level,
        Boss.ISGRIM,
        BossEvent.BossBarColor.BLUE,
        List.of(ROAR, BITE, LEAP, BREATH, HOWL, LAND));
  }

  @Override
  protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
  }

  @Override
  protected Move roar() {
    return ROAR;
  }

  @Override
  protected boolean usable(Move move, LivingEntity target) {
    if (move == HOWL) {
      return BossMinion.countOf(this) == 0;
    }
    return move != LEAP || (onGround() && target.getY() - getY() < LEAP_HEIGHT);
  }

  /** It circles its prey instead of standing still. */
  @Override
  protected void pause(LivingEntity target) {
    super.pause(target);
    if (horizontalCollision || random.nextInt(60) == 0) {
      circling = -circling;
    }
    getMoveControl().strafe(reach(target) < 4 ? -0.6F : 0, circling * 0.7F);
  }

  @Override
  protected void act(ServerLevel level, Move move, int tick) {
    if (move == BITE && tick == BITE.windUp()) {
      noise(SoundEvents.ZOGLIN_ATTACK, 2, 0.9F);
      // It snaps forward, so a step back is not enough, but a step aside is.
      Vec3 lunge = ahead().scale(0.7);
      setDeltaMovement(lunge.x, getDeltaMovement().y, lunge.z);
      swing(level, 4, 45, BITE_DAMAGE, 0.6);
    } else if (move == LEAP && tick >= LEAP.windUp() && leap(tick == LEAP.windUp())) {
      level.sendParticles(
          ParticleTypes.SNOWFLAKE, getX(), getY() + 0.2, getZ(), 40, 1.5, 0.1, 1.5, 0.1);
      dust(level, position(), 2, 30);
      slam(level, position(), 2.4, LEAP_DAMAGE, 0.8);
      begin(LAND);
    } else if (move == BREATH && tick >= BREATH.windUp() && tick < BREATH.windUp() + 40) {
      breathe(level, tick - BREATH.windUp());
    } else if (move == HOWL && tick == HOWL.windUp()) {
      BossMinion.call(level, this, Bosses.WINTER_WOLF, Math.min(MOST_WOLVES, 1 + crowd()));
    }
  }

  private void breathe(ServerLevel level, int tick) {
    LivingEntity target = getTarget();
    if (target != null) {
      // The breath follows slowly: running around it works, running away from it does not.
      face(target.position(), 2.5F);
    }
    Vec3 mouth = ahead(1.8).add(0, 1.6, 0);
    for (int i = 0; i < 7; i++) {
      Vec3 way =
          ahead()
              .yRot((random.nextFloat() - 0.5F) * 0.7F)
              .add(0, random.nextFloat() * 0.3 - 0.25, 0);
      level.sendParticles(
          i < 5 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD,
          mouth.x,
          mouth.y,
          mouth.z,
          0,
          way.x,
          way.y,
          way.z,
          0.45);
    }
    if (tick % 10 != 0) {
      return;
    }
    noise(SoundEvents.BREEZE_SHOOT, 1.5F, 0.6F);
    double least = Math.cos(Math.toRadians(BREATH_DEGREES));
    for (LivingEntity foe : foes(level, position(), BREATH_REACH)) {
      Vec3 to = foe.position().subtract(position()).horizontal();
      if (to.normalize().dot(ahead()) >= least
          && hasLineOfSight(foe)
          && strike(level, foe, this, BREATH_DAMAGE, 0)) {
        foe.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1), this);
        if (foe.canFreeze()) {
          foe.setTicksFrozen(foe.getTicksRequiredToFreeze() + 40);
        }
      }
    }
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return VOICE.growlSound().value();
  }

  @Override
  public float getVoicePitch() {
    return 0.55F + random.nextFloat() * 0.1F;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return VOICE.hurtSound().value();
  }

  @Override
  protected SoundEvent getDeathSound() {
    return VOICE.deathSound().value();
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(VOICE.stepSound().value(), 1F, 0.6F);
  }
}
