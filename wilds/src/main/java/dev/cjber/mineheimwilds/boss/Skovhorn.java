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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The Old Stag of the Meadows: it charges, and stomps lightning out of the ground. */
public final class Skovhorn extends BossMob {
  static final Move ROAR = Move.gesture("roar", 18, 40, 10, SoundEvents.RAVAGER_ROAR, 1.3F);
  static final Move GORE =
      new Move(
          "gore", 16, 30, 0, 3.6, 4, 24, 0, false, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 0.6F);
  static final Move CHARGE =
      new Move("charge", 24, 56, 6, 22, 5, 26, 80, false, SoundEvents.HORSE_ANGRY, 0.5F);
  static final Move STOMP =
      new Move("stomp", 22, 44, 0, 9, 3, 28, 120, false, SoundEvents.HORSE_BREATHE, 0.5F);
  static final Move BOLT =
      new Move("bolt", 20, 36, 4, 48, 2, 24, 140, true, SoundEvents.BREEZE_INHALE, 0.6F);
  static final Move DAZED = Move.gesture("dazed", 0, 48, 0, SoundEvents.GOAT_RAM_IMPACT, 0.5F);

  private static final float GORE_DAMAGE = 6;
  private static final float CHARGE_DAMAGE = 9;
  private static final float RING_DAMAGE = 5;
  private static final float BOLT_DAMAGE = 7;
  // Far enough behind the first that a player is back on the ground to jump it too.
  private static final int SECOND_RING = 20;
  private static final double CHARGE_SPEED = 0.75;

  public Skovhorn(EntityType<Skovhorn> type, Level level) {
    super(
        type,
        level,
        Boss.SKOVHORN,
        BossEvent.BossBarColor.GREEN,
        List.of(ROAR, GORE, CHARGE, STOMP, BOLT, DAZED));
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
  protected void act(ServerLevel level, Move move, int tick) {
    if (move == GORE && tick == GORE.windUp()) {
      noise(SoundEvents.GOAT_RAM_IMPACT, 2, 0.7F);
      swing(level, 4, 60, GORE_DAMAGE, 1);
    } else if (move == CHARGE && tick > CHARGE.windUp() && tick < CHARGE.length() - 4) {
      charge(level, tick);
    } else if (move == STOMP
        && (tick == STOMP.windUp() || (fast() && tick == STOMP.windUp() + SECOND_RING))) {
      noise(SoundEvents.MACE_SMASH_GROUND, 2, 0.8F);
      noise(SoundEvents.TRIDENT_THUNDER.value(), 1, 1.6F);
      Spell.cast(level, this, Spell.Kind.RING, position(), null, RING_DAMAGE);
    } else if (move == BOLT && tick == BOLT.windUp()) {
      callBolts(level);
    }
  }

  private void charge(ServerLevel level, int tick) {
    // It hits its head at a wall, not at the first step up a slope.
    if (horizontalCollision && tick > CHARGE.windUp() + 3) {
      level.sendParticles(
          ParticleTypes.CLOUD, ahead(1.5).x, getY() + 1.8, ahead(1.5).z, 12, 0.4, 0.4, 0.4, 0.05);
      begin(DAZED);
      return;
    }
    Vec3 run = ahead().scale(CHARGE_SPEED);
    setDeltaMovement(run.x, getDeltaMovement().y, run.z);
    trample(level, 0.4, CHARGE_DAMAGE, 1.6);
    if (tick % 4 == 0) {
      noise(SoundEvents.HORSE_GALLOP, 2, 0.6F);
    }
  }

  private void callBolts(ServerLevel level) {
    LivingEntity target = getTarget();
    if (target == null) {
      return;
    }
    noise(SoundEvents.LIGHTNING_BOLT_THUNDER, 1, 1.4F);
    Vec3 at = target.position();
    boltAt(level, at.x, at.z, target);
    if (fast()) {
      // Two more to the sides, so that the way out is a choice.
      Vec3 aside =
          at.subtract(position()).horizontal().normalize().yRot((float) Math.PI / 2).scale(4);
      boltAt(level, at.x + aside.x, at.z + aside.z, target);
      boltAt(level, at.x - aside.x, at.z - aside.z, target);
    }
  }

  private void boltAt(ServerLevel level, double x, double z, LivingEntity target) {
    Vec3 at = Ground.struckFromSky(target, x, z);
    Spell.cast(level, this, Spell.Kind.BOLT, at, null, BOLT_DAMAGE);
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return SoundEvents.DONKEY_AMBIENT;
  }

  @Override
  public float getVoicePitch() {
    return 0.5F + random.nextFloat() * 0.1F;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return SoundEvents.GOAT_SCREAMING_HURT;
  }

  @Override
  protected SoundEvent getDeathSound() {
    return SoundEvents.GOAT_SCREAMING_DEATH;
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(SoundEvents.HORSE_STEP, 0.6F, 0.6F);
  }
}
