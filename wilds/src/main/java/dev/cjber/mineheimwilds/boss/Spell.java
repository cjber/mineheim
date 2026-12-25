package dev.cjber.mineheimwilds.boss;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Something a boss calls up at a place. It lies there as a mark for a while, strikes everyone
 * within its circle, and may leave the ground dangerous. It never touches a block.
 */
public final class Spell extends Entity {
  /** Everything a boss can call up. The ticks run from its appearance. */
  public enum Kind {
    /** Lightning. */
    BOLT(26, 10, 2, 0),
    /** A root that shoots out of the ground. */
    ROOT(18, 22, 1.2, 0),
    /** A burning lump from the sky, which leaves the ground on fire. */
    EMBER(30, 90, 1.6, 0),
    /** Fire that breaks out of the ground, and stays a while. */
    FLAME(16, 60, 1.4, 0),
    /** A thrown lump of bog, which leaves a poisonous cloud. */
    BOG(24, 120, 3, 0),
    /** Lightning that runs outwards over the ground. */
    RING(0, 21, 10, 0.5);

    private final int delay;
    private final int linger;
    private final double radius;
    private final double growth;

    Kind(int delay, int linger, double radius, double growth) {
      this.delay = delay;
      this.linger = linger;
      this.radius = radius;
      this.growth = growth;
    }

    /** How long the mark shows before the strike. */
    public int delay() {
      return delay;
    }

    /** How long it stays after the strike. */
    public int linger() {
      return linger;
    }

    public double radius() {
      return radius;
    }

    /** How far a ring has run after this many ticks. */
    public double grown(float ticks) {
      return Math.min(radius, 1 + growth * ticks);
    }
  }

  private static final EntityDataAccessor<Byte> KIND =
      SynchedEntityData.defineId(Spell.class, EntityDataSerializers.BYTE);
  private static final EntityDataAccessor<Vector3fc> FROM =
      SynchedEntityData.defineId(Spell.class, EntityDataSerializers.VECTOR3);

  private static final double BOG_ARC = 2.5;
  private static final double RING_WIDTH = 0.7;
  private static final float SCORCH_DAMAGE = 3;

  private @Nullable BossMob owner;
  private float damage;
  private final Set<UUID> struck = new HashSet<>();

  public Spell(EntityType<Spell> type, Level level) {
    super(type, level);
    noPhysics = true;
  }

  /**
   * Calls a spell up on the ground.
   *
   * @param from where the lump comes from, if it is thrown
   */
  static Spell cast(
      ServerLevel level, BossMob owner, Kind kind, Vec3 at, @Nullable Vec3 from, float damage) {
    Spell spell = new Spell(Bosses.SPELL, level);
    spell.owner = owner;
    spell.damage = damage;
    spell.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
    spell.entityData.set(KIND, (byte) kind.ordinal());
    if (from != null) {
      spell.entityData.set(FROM, from.subtract(at).toVector3f());
    }
    level.addFreshEntity(spell);
    return spell;
  }

  public Kind kind() {
    return Kind.values()[entityData.get(KIND)];
  }

  /** Where a thrown lump starts, seen from here. */
  public Vector3fc from() {
    return entityData.get(FROM);
  }

  /** Where the lump is after this many ticks, seen from here. Bog is lobbed, embers fall. */
  public Vec3 lump(float ticks) {
    float way = Math.min(ticks / kind().delay(), 1);
    double arc = kind() == Kind.BOG ? BOG_ARC * 4 * way * (1 - way) : 0;
    return new Vec3(from()).scale(1 - way).add(0, arc, 0);
  }

  @Override
  public void tick() {
    super.tick();
    int age = tickCount - kind().delay();
    if (level().isClientSide()) {
      sparkle(age);
    } else if (level() instanceof ServerLevel level) {
      if (owner == null || !owner.isAlive() || owner.returning() || age > kind().linger()) {
        discard();
      } else {
        work(level, owner, age);
      }
    }
  }

  private void work(ServerLevel level, BossMob owner, int age) {
    Kind kind = kind();
    if (kind == Kind.RING) {
      run(level, owner, age);
      return;
    }
    if (tickCount == 1) {
      warn(kind);
    }
    if (age == 0) {
      sound(kind);
      for (LivingEntity foe : owner.foes(level, position(), kind.radius())) {
        if (near(foe) && owner.strike(level, foe, this, damage, 0) && kind == Kind.ROOT) {
          foe.setDeltaMovement(foe.getDeltaMovement().add(0, 0.4, 0));
          foe.hurtMarked = true;
        }
      }
    } else if (age > 0 && age % 10 == 0 && kind != Kind.BOLT && kind != Kind.ROOT) {
      for (LivingEntity foe : owner.foes(level, position(), kind.radius())) {
        if (near(foe)) {
          if (kind != Kind.BOG) {
            foe.hurtServer(level, level.damageSources().inFire(), SCORCH_DAMAGE);
          } else if (!foe.hasEffect(MobEffects.POISON)) {
            // Renewed every time, it would never get to its first damage.
            foe.addEffect(new MobEffectInstance(MobEffects.POISON, 60), owner);
          }
        }
      }
    }
  }

  /** The ring runs over steps and strikes whoever stands in it. Only a jump clears it. */
  private void run(ServerLevel level, BossMob owner, int age) {
    double radius = kind().grown(age);
    for (LivingEntity foe : owner.foes(level, position(), radius + RING_WIDTH)) {
      double distance = foe.position().subtract(position()).horizontalDistance();
      boolean low = foe.getY() - Ground.under(foe) < 0.4;
      if (Math.abs(distance - radius) < RING_WIDTH && low && struck.add(foe.getUUID())) {
        owner.strike(level, foe, owner, damage, 0.4);
      }
    }
  }

  private boolean near(LivingEntity foe) {
    return Math.abs(foe.getY() - getY()) < 2.2;
  }

  private void warn(Kind kind) {
    switch (kind) {
      case BOLT -> play(SoundEvents.BREEZE_CHARGE, 1.5F, 0.6F);
      case ROOT -> play(SoundEvents.SNIFFER_DIGGING, 1.5F, 0.7F);
      case EMBER, FLAME -> play(SoundEvents.FIRE_AMBIENT, 1.5F, 0.6F);
      case BOG, RING -> {}
    }
  }

  private void sound(Kind kind) {
    switch (kind) {
      case BOLT -> {
        play(SoundEvents.LIGHTNING_BOLT_IMPACT, 2, 1.1F);
        play(SoundEvents.TRIDENT_THUNDER.value(), 1.5F, 1.3F);
      }
      case ROOT -> play(SoundEvents.ROOTS_BREAK, 2, 0.6F);
      case EMBER -> play(SoundEvents.GENERIC_EXPLODE.value(), 1, 1.4F);
      case FLAME -> play(SoundEvents.FIRECHARGE_USE, 1.5F, 0.7F);
      case BOG -> play(SoundEvents.SLIME_ATTACK, 2, 0.5F);
      case RING -> {}
    }
  }

  private void play(SoundEvent sound, float volume, float pitch) {
    level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
  }

  /** The particles, on the client. */
  private void sparkle(int age) {
    Kind kind = kind();
    switch (kind) {
      case BOLT -> {
        if (age < 0) {
          scatter(ParticleTypes.ELECTRIC_SPARK, 2, 0.1);
        } else if (age == 0) {
          scatter(ParticleTypes.ELECTRIC_SPARK, 30, 0.6);
          scatter(ParticleTypes.LARGE_SMOKE, 6, 0.05);
        }
      }
      case ROOT -> {
        BlockState ground =
            level().getBlockState(BlockPos.containing(getX(), getY() - 0.1, getZ()));
        ParticleOptions soil = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        if (age < 0) {
          scatter(soil, 3, 0.1);
        } else if (age == 0) {
          scatter(soil, 30, 0.4);
        }
      }
      case EMBER, FLAME -> {
        if (age == 0) {
          scatter(ParticleTypes.LAVA, 10, 0.2);
          scatter(ParticleTypes.FLAME, 24, 0.12);
          scatter(ParticleTypes.LARGE_SMOKE, 8, 0.05);
        } else if (age > 0 && age < kind.linger() - 10) {
          scatter(ParticleTypes.FLAME, 1, 0.03);
        } else if (age < 0 && kind == Kind.FLAME) {
          scatter(ParticleTypes.SMALL_FLAME, 2, 0.03);
        } else if (age < 0) {
          trail(ParticleTypes.FLAME);
          trail(ParticleTypes.LARGE_SMOKE);
        }
      }
      case BOG -> {
        if (age < 0) {
          trail(ParticleTypes.ITEM_SLIME);
        } else if (age == 0) {
          scatter(ParticleTypes.ITEM_SLIME, 30, 0.3);
        } else if (age > 0 && age < kind.linger() - 20) {
          scatter(ParticleTypes.ITEM_SLIME, 1, 0.05);
        }
      }
      case RING -> {}
    }
  }

  private void trail(ParticleOptions particle) {
    Vec3 lump = position().add(lump(tickCount));
    level().addParticle(particle, lump.x, lump.y, lump.z, 0, 0, 0);
  }

  private void scatter(ParticleOptions particle, int count, double speed) {
    double radius = kind().radius();
    for (int i = 0; i < count; i++) {
      double angle = random.nextDouble() * Math.PI * 2;
      double distance = Math.sqrt(random.nextDouble()) * radius;
      level()
          .addParticle(
              particle,
              getX() + Math.cos(angle) * distance,
              getY() + 0.1,
              getZ() + Math.sin(angle) * distance,
              (random.nextDouble() - 0.5) * speed,
              random.nextDouble() * speed,
              (random.nextDouble() - 0.5) * speed);
    }
  }

  @Override
  protected void defineSynchedData(SynchedEntityData.Builder entityData) {
    entityData.define(KIND, (byte) 0);
    entityData.define(FROM, new Vector3f());
  }

  @Override
  public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
    return false;
  }

  // Its type is never saved.

  @Override
  protected void readAdditionalSaveData(ValueInput input) {}

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {}
}
