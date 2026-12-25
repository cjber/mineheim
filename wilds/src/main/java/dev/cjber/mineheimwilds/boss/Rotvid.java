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

/** The Rootfather of the Black Forest: a slow walking tree that fights with the ground itself. */
public final class Rotvid extends BossMob {
  static final Move ROAR = Move.gesture("roar", 20, 44, 10, SoundEvents.WARDEN_ROAR, 0.7F);
  static final Move SWIPE =
      new Move("swipe", 18, 34, 0, 4.4, 4, 26, 0, false, SoundEvents.CREAKING_SWAY, 0.5F);
  static final Move SLAM =
      new Move("slam", 24, 44, 2, 6.5, 4, 32, 60, false, SoundEvents.CREAKING_ACTIVATE, 0.5F);
  static final Move ROOTS =
      new Move("roots", 18, 60, 3, 40, 3, 26, 120, true, SoundEvents.WARDEN_EMERGE, 1.4F);
  static final Move CALL =
      new Move("call", 24, 44, 0, 30, 2, 24, 480, true, SoundEvents.EVOKER_PREPARE_SUMMON, 0.6F);

  private static final float SWIPE_DAMAGE = 8;
  private static final float SLAM_DAMAGE = 11;
  private static final float ROOT_DAMAGE = 8;
  private static final int ROOT_GAP = 8;
  private static final int MOST_SAPLINGS = 4;

  public Rotvid(EntityType<Rotvid> type, Level level) {
    super(
        type,
        level,
        Boss.ROTVID,
        BossEvent.BossBarColor.YELLOW,
        List.of(ROAR, SWIPE, SLAM, ROOTS, CALL));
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
    return move != CALL || BossMinion.countOf(this) < 2;
  }

  @Override
  protected void act(ServerLevel level, Move move, int tick) {
    if (move == SWIPE && tick == SWIPE.windUp()) {
      noise(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5F);
      swing(level, 5, 80, SWIPE_DAMAGE, 1.2);
    } else if (move == SLAM && tick == SLAM.windUp()) {
      noise(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.7F);
      dust(level, ahead(3), 0.8, 30);
      dust(level, ahead(5.5), 0.8, 30);
      line(level, 7, 1.3, SLAM_DAMAGE, 0.8);
    } else if (move == ROOTS) {
      int since = tick - ROOTS.windUp();
      if (since >= 0 && since % ROOT_GAP == 0 && since / ROOT_GAP < (fast() ? 6 : 4)) {
        raiseRoot(level);
      }
    } else if (move == CALL && tick == CALL.windUp()) {
      BossMinion.call(level, this, Bosses.SAPLING, Math.min(MOST_SAPLINGS, 1 + crowd()));
    }
  }

  private void raiseRoot(ServerLevel level) {
    LivingEntity target = getTarget();
    if (target != null) {
      Vec3 at = new Vec3(target.getX(), Ground.under(target), target.getZ());
      Spell.cast(level, this, Spell.Kind.ROOT, at, null, ROOT_DAMAGE);
    }
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return SoundEvents.CREAKING_AMBIENT;
  }

  @Override
  public float getVoicePitch() {
    return 0.5F + random.nextFloat() * 0.1F;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return SoundEvents.WOOD_BREAK;
  }

  @Override
  protected SoundEvent getDeathSound() {
    return SoundEvents.CREAKING_DEATH;
  }

  @Override
  protected void playStepSound(BlockPos pos, BlockState state) {
    playSound(SoundEvents.WARDEN_STEP, 0.8F, 0.7F);
  }
}
