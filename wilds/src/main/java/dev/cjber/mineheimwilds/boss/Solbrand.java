package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import java.util.List;
import net.minecraft.core.BlockPos;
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

/** The Ember Giant of the Plains: a burning sword, and a sky that burns with it. */
public final class Solbrand extends BossMob {
  static final Move ROAR = Move.gesture("roar", 22, 46, 10, SoundEvents.ENDER_DRAGON_GROWL, 0.8F);
  static final Move SWEEP =
      new Move("sweep", 18, 46, 0, 5.8, 5, 24, 0, false, SoundEvents.BLAZE_AMBIENT, 0.5F);
  static final Move CLEAVE =
      new Move("cleave", 26, 50, 2, 7.6, 4, 32, 60, false, SoundEvents.IRON_GOLEM_DEATH, 0.5F);
  static final Move EMBERS =
      new Move("embers", 22, 54, 4, 48, 3, 24, 180, true, SoundEvents.PIGLIN_BRUTE_ANGRY, 0.4F);
  static final Move PLUNGE =
      new Move("plunge", 24, 56, 0, 7, 2, 30, 200, false, SoundEvents.FIRECHARGE_USE, 0.4F);

  private static final float SWEEP_DAMAGE = 16;
  private static final float CLEAVE_DAMAGE = 20;
  private static final float EMBER_DAMAGE = 12;
  private static final float FLAME_DAMAGE = 10;
  private static final int BACK_SWEEP = 14;
  private static final int EMBER_GAP = 3;
  private static final int WAVE_GAP = 12;

  public Solbrand(EntityType<Solbrand> type, Level level) {
    super(
        type,
        level,
        Boss.SOLBRAND,
        BossEvent.BossBarColor.RED,
        List.of(ROAR, SWEEP, CLEAVE, EMBERS, PLUNGE));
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
    if (move == SWEEP) {
      if (tick == SWEEP.windUp() || (fast() && tick == SWEEP.windUp() + BACK_SWEEP)) {
        noise(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.4F);
        noise(SoundEvents.BLAZE_SHOOT, 1.5F, 0.6F);
        swing(level, 6.2, 80, SWEEP_DAMAGE, 1.2);
      }
    } else if (move == CLEAVE && tick == CLEAVE.windUp()) {
      noise(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.6F);
      dust(level, ahead(5), 1, 40);
      line(level, 8, 1.3, CLEAVE_DAMAGE, 1);
      flame(level, ahead(4));
      flame(level, ahead(6.8));
    } else if (move == EMBERS) {
      int since = tick - EMBERS.windUp();
      if (since >= 0 && since % EMBER_GAP == 0 && since / EMBER_GAP < (fast() ? 9 : 6)) {
        dropEmber(level, since == 0);
      }
    } else if (move == PLUNGE) {
      if (tick == PLUNGE.windUp()) {
        noise(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.5F);
        dust(level, ahead(1.5), 0.8, 30);
        flames(level, 3, 6);
      } else if (tick == PLUNGE.windUp() + WAVE_GAP) {
        flames(level, 6, 12);
      }
    }
  }

  private void flames(ServerLevel level, double radius, int count) {
    for (int i = 0; i < count; i++) {
      flame(level, position().add(ahead().yRot((float) (Math.PI * 2 * i / count)).scale(radius)));
    }
  }

  private void flame(ServerLevel level, Vec3 at) {
    Vec3 ground = new Vec3(at.x, Ground.below(level, at.x, at.y + 1, at.z), at.z);
    Spell.cast(level, this, Spell.Kind.FLAME, ground, null, FLAME_DAMAGE);
  }

  private void dropEmber(ServerLevel level, boolean onTarget) {
    LivingEntity target = getTarget();
    if (target == null) {
      return;
    }
    double x = target.getX() + (onTarget ? 0 : (random.nextDouble() - 0.5) * 11);
    double z = target.getZ() + (onTarget ? 0 : (random.nextDouble() - 0.5) * 11);
    Vec3 at = Ground.struckFromSky(target, x, z);
    Vec3 from = at.add(ahead().scale(-4)).add(0, Ground.SKY, 0);
    Spell.cast(level, this, Spell.Kind.EMBER, at, from, EMBER_DAMAGE);
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return SoundEvents.BLAZE_AMBIENT;
  }

  @Override
  public float getVoicePitch() {
    return 0.45F + random.nextFloat() * 0.1F;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return SoundEvents.IRON_GOLEM_HURT;
  }

  @Override
  protected SoundEvent getDeathSound() {
    return SoundEvents.IRON_GOLEM_DEATH;
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(SoundEvents.IRON_GOLEM_STEP, 1F, 0.5F);
  }
}
