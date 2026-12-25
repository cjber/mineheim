package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Danger;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A helper a boss calls: it fights the boss's target, leaves nothing, and goes when the boss does.
 */
public final class BossMinion extends Monster {
  private static final int FORSAKEN_TICKS = 100;
  private static final double NEAR_BOSS = 48;

  private final Voice voice;
  private @Nullable UUID master;
  private int forsaken;

  /** What it sounds like. */
  record Voice(
      SoundEvent ambient, SoundEvent hurt, SoundEvent death, SoundEvent step, float pitch) {
    static final Voice SAPLING =
        new Voice(
            SoundEvents.CREAKING_AMBIENT,
            SoundEvents.AZALEA_LEAVES_BREAK,
            SoundEvents.ROOTS_BREAK,
            SoundEvents.CREAKING_STEP,
            1.6F);
    static final Voice WINTER_WOLF = wolf();

    private static Voice wolf() {
      WolfSoundVariant.WolfSoundSet sounds =
          SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.ANGRY).adultSounds();
      return new Voice(
          sounds.growlSound().value(),
          sounds.hurtSound().value(),
          sounds.deathSound().value(),
          sounds.stepSound().value(),
          0.9F);
    }
  }

  BossMinion(EntityType<BossMinion> type, Level level, Voice voice) {
    super(type, level);
    this.voice = voice;
    this.xpReward = 0;
  }

  /** Calls helpers up around a boss. */
  static void call(ServerLevel level, BossMob boss, EntityType<BossMinion> type, int count) {
    float start = boss.getRandom().nextFloat() * Mth.TWO_PI;
    for (int i = 0; i < count; i++) {
      Vec3 around = new Vec3(3.2, 0, 0).yRot(start + Mth.TWO_PI * i / count);
      Vec3 at = boss.position().add(around);
      double y = Ground.below(level, at.x, at.y + 1, at.z);
      BossMinion minion = type.create(level, EntitySpawnReason.MOB_SUMMONED);
      if (minion == null) {
        return;
      }
      minion.snapTo(at.x, y, at.z, boss.getYRot(), 0);
      if (!level.noCollision(minion)) {
        minion.snapTo(boss.getX(), boss.getY(), boss.getZ(), boss.getYRot(), 0);
      }
      minion.master = boss.getUUID();
      Danger.preset(minion, new Danger(boss.boss().tier(), 0));
      minion.setTarget(boss.getTarget());
      level.addFreshEntity(minion);
      minion.puff(level);
    }
  }

  static int countOf(BossMob boss) {
    return boss.level()
        .getEntitiesOfClass(
            BossMinion.class,
            boss.getBoundingBox().inflate(NEAR_BOSS),
            minion -> boss.getUUID().equals(minion.master))
        .size();
  }

  @Override
  protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
    goalSelector.addGoal(1, new MeleeAttackGoal(this, 1, true));
  }

  @Override
  protected void customServerAiStep(ServerLevel level) {
    super.customServerAiStep(level);
    if (tickCount % 10 != 0) {
      return;
    }
    if (master != null
        && level.getEntity(master) instanceof BossMob boss
        && boss.isAlive()
        && !boss.returning()) {
      forsaken = 0;
      LivingEntity target = getTarget();
      if (target == null || !target.isAlive()) {
        setTarget(boss.getTarget());
      }
    } else {
      forsaken += 10;
      if (forsaken >= FORSAKEN_TICKS) {
        puff(level);
        discard();
      }
    }
  }

  private void puff(ServerLevel level) {
    level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.5, getZ(), 12, 0.3, 0.4, 0.3, 0.02);
  }

  @Override
  public void checkDespawn() {
    // It goes when its boss does.
  }

  @Override
  protected boolean shouldDropLoot(ServerLevel level) {
    return false;
  }

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {
    super.addAdditionalSaveData(output);
    output.storeNullable("master", UUIDUtil.CODEC, master);
  }

  @Override
  protected void readAdditionalSaveData(ValueInput input) {
    super.readAdditionalSaveData(input);
    master = input.read("master", UUIDUtil.CODEC).orElse(null);
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return voice.ambient();
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return voice.hurt();
  }

  @Override
  protected SoundEvent getDeathSound() {
    return voice.death();
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(voice.step(), 0.3F, voice.pitch());
  }

  @Override
  public float getVoicePitch() {
    return voice.pitch();
  }
}
