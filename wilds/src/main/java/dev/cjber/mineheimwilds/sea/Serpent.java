package dev.cjber.mineheimwilds.sea;

import dev.cjber.mineheimwilds.mixin.sea.EntityAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A sea serpent. It swims rings around a vessel, rises beside it, rears back and strikes at one of
 * the crew. Only its head moves by itself: the body lies along the path the head has taken.
 */
public final class Serpent extends Mob implements Enemy {
  /** What the serpent is doing. The order is what the client is sent. */
  public enum State {
    CIRCLE,
    RISE,
    WATCH,
    REAR,
    STRIKE,
    REEL,
    DIVE,
    LEAVE;

    /** Standing out of the water beside the vessel, and carried along with it. */
    boolean raised() {
      return this == RISE || this == WATCH || this == REAR || this == STRIKE || this == REEL;
    }
  }

  /** The thickness of each length of the body, from the neck to the tail. */
  private static final float[] WIDTHS = {
    0.9f, 0.9f, 0.9f, 1.1f, 1.1f, 1.1f, 1.1f, 1.1f, 1.1f, 0.9f, 0.9f, 0.9f, 0.7f, 0.7f, 0.7f, 0.5f
  };

  public static final int SEGMENTS = WIDTHS.length;
  private static final double NECK = 1.1;
  private static final double SPACING = 1.22;
  private static final double BODY = NECK + SPACING * SEGMENTS;

  /** Ticks from the first sign of a strike to the strike, and to the moment its aim is fixed. */
  public static final int REAR_TICKS = 30;

  private static final int AIM_TICKS = 20;
  private static final int STRIKE_TICKS = 6;
  private static final double STRIKE_REACH = 12;
  private static final double BITE = 0.7;
  private static final int BLOCKED_TICKS = 34;
  private static final int MISSED_TICKS = 18;
  private static final int BITTEN_TICKS = 8;
  private static final int STRIKES = 2;

  private static final double RING = 11;
  private static final double CRUISE = 0.45;
  private static final double SPRINT = 1.1;
  private static final double WAVE_LENGTH = 13;
  private static final double SIGHT = 48;
  private static final int PATIENCE = 4800;

  /** How far from the hull it stands: out where the crew can see it, with its neck in reach. */
  private static final double STAND = 1.8;

  private static final int LEAVING_TICKS = 60;
  private static final int SINKING_TICKS = 60;

  private static final EntityDataAccessor<Byte> STATE =
      SynchedEntityData.defineId(Serpent.class, EntityDataSerializers.BYTE);
  private static final EntityDataAccessor<Integer> VESSEL =
      SynchedEntityData.defineId(Serpent.class, EntityDataSerializers.INT);
  private static final State[] STATES = State.values();

  private final SerpentPart[] parts = new SerpentPart[SEGMENTS];
  private @Nullable Trail trail;
  private @Nullable Entity lastVessel;
  private Vec3 lastVesselPos = Vec3.ZERO;

  /** How far the vessel moved this tick, along the water. */
  private Vec3 drift = Vec3.ZERO;

  private float jaw;
  private float oldJaw;

  private @Nullable Player prey;
  private int stateTicks;
  private int circleTicks = 200;
  private int turn = 1;
  private int leg;
  private int strikes;
  private int reelTicks;
  private boolean bitten;
  private boolean blocked;
  private double surface;
  private double swimHeight = -Sea.DEEP;
  private double swell;
  private double wave;
  private Vec3 motion = Vec3.ZERO;

  /** Where the serpent stands beside the vessel: which way from it, and how far along the hull. */
  private Vec3 side = new Vec3(1, 0, 0);

  private Vec3 along = Vec3.ZERO;
  private Vec3 aim = Vec3.ZERO;
  private Vec3 strikeFrom = Vec3.ZERO;

  public Serpent(EntityType<? extends Serpent> type, Level level) {
    super(type, level);
    for (int i = 0; i < SEGMENTS; i++) {
      parts[i] = new SerpentPart(this, WIDTHS[i]);
    }
    // The game finds a part that was hit by an id counted on from the serpent's own.
    setId(EntityAccessor.mineheim_wilds$counter().getAndAdd(SEGMENTS + 1) + 1);
    noPhysics = true;
    setNoGravity(true);
    xpReward = 40;
    lookControl =
        new LookControl(this) {
          @Override
          protected boolean resetXRotOnTick() {
            return false;
          }
        };
  }

  static AttributeSupplier.Builder attributes() {
    return createMobAttributes()
        .add(Attributes.MAX_HEALTH, 150)
        .add(Attributes.ARMOR, 4)
        .add(Attributes.ATTACK_DAMAGE, 10)
        .add(Attributes.KNOCKBACK_RESISTANCE, 1)
        .add(Attributes.FOLLOW_RANGE, SIGHT);
  }

  @Override
  protected void defineSynchedData(SynchedEntityData.Builder builder) {
    super.defineSynchedData(builder);
    builder.define(STATE, (byte) 0);
    builder.define(VESSEL, 0);
  }

  @Override
  public void setId(int id) {
    super.setId(id);
    for (int i = 0; i < parts.length; i++) {
      parts[i].setId(id + i + 1);
    }
  }

  public State state() {
    return STATES[entityData.get(STATE)];
  }

  public SerpentPart[] parts() {
    return parts;
  }

  /** How far the jaw hangs open, from 0 to 1. */
  public float jaw(float partialTicks) {
    return Mth.lerp(partialTicks, oldJaw, jaw);
  }

  /** The box around the whole body. */
  public AABB bodyBox() {
    AABB box = getBoundingBox();
    for (SerpentPart part : parts) {
      box = box.minmax(part.getBoundingBox());
    }
    return box;
  }

  private Vec3 middle() {
    return position().add(0, getBbHeight() / 2, 0);
  }

  private void moveTo(Vec3 middle) {
    setPos(middle.x, middle.y - getBbHeight() / 2, middle.z);
  }

  private @Nullable Entity vessel() {
    int id = entityData.get(VESSEL);
    return id == 0 ? null : level().getEntity(id);
  }

  static boolean isPrey(Player player) {
    return player.isAlive() && !player.isCreative() && !player.isSpectator();
  }

  @Override
  public void tick() {
    followVessel();
    boolean wasUnder = isUnder();
    super.tick();
    boolean settled = trail != null && trail.head().distanceTo(middle()) < 8;
    if (trail == null || !settled) {
      Double water = Sea.surface(level(), middle());
      trail =
          new Trail(
              middle(),
              Vec3.directionFromRotation(0, getYRot()).reverse(),
              water == null ? middle().y : water - 4,
              BODY + 4);
    } else if (state().raised()) {
      trail.shift(drift);
    }
    trail.follow(middle());
    for (int i = 0; i < SEGMENTS; i++) {
      parts[i].place(trail.smooth(NECK + SPACING * i), settled);
    }
    if (level().isClientSide()) {
      oldJaw = jaw;
      State state = state();
      boolean open = state == State.REAR || state == State.STRIKE;
      jaw = Mth.approach(jaw, open ? 1 : 0, open ? 0.12f : 0.34f);
      splash();
    } else if (wasUnder != isUnder() && isAlive()) {
      playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2, 0.6f);
    }
  }

  private void followVessel() {
    Entity vessel = vessel();
    drift = Vec3.ZERO;
    if (vessel != null) {
      if (vessel == lastVessel) {
        Vec3 moved = vessel.position().subtract(lastVesselPos).multiply(1, 0, 1);
        drift = moved.length() < 4 ? moved : Vec3.ZERO;
      }
      lastVesselPos = vessel.position();
    }
    lastVessel = vessel;
  }

  private boolean isUnder() {
    return Sea.isWater(level(), BlockPos.containing(middle()));
  }

  /** Spray wherever the body breaks the surface. */
  private void splash() {
    breakSurface(this);
    for (SerpentPart part : parts) {
      breakSurface(part);
    }
  }

  private void breakSurface(Entity part) {
    AABB box = part.getBoundingBox();
    double speed = part.position().distanceTo(new Vec3(part.xo, part.yo, part.zo));
    BlockPos bottom = BlockPos.containing(part.getX(), box.minY - 0.3, part.getZ());
    if (speed < 0.05
        || !Sea.isWater(level(), bottom)
        || Sea.isWater(level(), BlockPos.containing(part.getX(), box.maxY + 0.3, part.getZ()))) {
      return;
    }
    Double top = Sea.surface(level(), Vec3.atCenterOf(bottom));
    if (top == null) {
      return;
    }
    int drops = 1 + (int) (speed * 8);
    for (int i = 0; i < drops; i++) {
      double x = part.getRandomX(0.8);
      double z = part.getRandomZ(0.8);
      level().addParticle(ParticleTypes.SPLASH, x, top + 0.1, z, 0, 0.2, 0);
      if (random.nextInt(3) == 0) {
        level()
            .addParticle(
                ParticleTypes.CLOUD,
                x,
                top + 0.2,
                z,
                (x - part.getX()) * 0.06,
                0.05 + speed * 0.12,
                (z - part.getZ()) * 0.06);
      }
    }
  }

  @Override
  protected void customServerAiStep(ServerLevel level) {
    State state = state();
    if ((lastVessel == null || tickCount % 10 == 0)
        && state != State.LEAVE
        && state != State.STRIKE
        && !keepsHunting(level)) {
      enter(State.LEAVE);
    }
    stateTicks++;
    Entity vessel = vessel();
    if (vessel == null) {
      leave(null);
      return;
    }
    switch (state()) {
      case CIRCLE -> circle(vessel);
      case RISE -> rise(vessel);
      case WATCH -> watch(vessel);
      case REAR -> rear(vessel);
      case STRIKE -> strike(level);
      case REEL -> reel();
      case DIVE -> dive(vessel);
      case LEAVE -> leave(vessel);
    }
  }

  private void enter(State state) {
    entityData.set(STATE, (byte) state.ordinal());
    stateTicks = 0;
    leg = 0;
  }

  /** Looks for the crew, and for reasons to give up. */
  private boolean keepsHunting(ServerLevel level) {
    if (prey == null || !canHunt(prey)) {
      prey = nearestPrey(level);
      if (prey == null) {
        return false;
      }
    }
    AbstractBoat boat = Sea.vessel(prey);
    Entity vessel = boat != null ? boat : prey;
    if (vessel != lastVessel) {
      entityData.set(VESSEL, vessel.getId());
      lastVessel = vessel;
      lastVesselPos = vessel.position();
    }
    Double water = Sea.surface(level, vessel.position());
    if (water == null) {
      return false;
    }
    surface = water;
    return tickCount < PATIENCE
        && SerpentSpawner.hunts(level)
        && Sea.isDeep(level, vessel.position(), surface);
  }

  private boolean canHunt(Player player) {
    return isPrey(player)
        && player.level() == level()
        && player.position().subtract(position()).horizontalDistance() < SIGHT;
  }

  private @Nullable Player nearestPrey(ServerLevel level) {
    Player nearest = null;
    for (Player player : level.players()) {
      if (canHunt(player) && (nearest == null || distanceToSqr(player) < distanceToSqr(nearest))) {
        nearest = player;
      }
    }
    return nearest;
  }

  /** Swims a ring around the hull in long humps, leaps once, then sinks to come up beside it. */
  private void circle(Entity vessel) {
    Vec3 out = outward(vessel);
    boolean sinking = stateTicks > circleTicks;
    if (sinking && isReadyToRise(vessel, out)) {
      startRise(vessel, out);
      return;
    }
    double angle = Math.atan2(out.z, out.x) + turn * 0.45;
    Vec3 ahead = new Vec3(Math.cos(angle), 0, Math.sin(angle));
    Vec3 goal = vessel.position().add(ahead.scale(Sea.reach(vessel, ahead) + RING));
    Vec3 to = goal.subtract(middle()).multiply(1, 0, 1);
    double speed = to.length() > 12 ? CRUISE * 1.8 : CRUISE;
    Vec3 swim = to.normalize().scale(speed).add(drift);
    if (swim.length() > SPRINT) {
      swim = swim.normalize().scale(SPRINT);
    }
    motion = motion.multiply(1, 0, 1).lerp(swim, 0.2);

    wave += CRUISE / WAVE_LENGTH * Math.PI * 2;
    boolean leaping = stateTicks > circleTicks / 2 && stateTicks < circleTicks / 2 + 29;
    double humps = leaping ? 4.5 : 1.6;
    swell = Mth.lerp(0.12, swell, sinking || swimHeight < -4 ? 0 : humps);
    swimHeight = approach(swimHeight, sinking ? -4 : -0.3, 0.12);
    double height = surface + swimHeight + swell * Math.sin(wave);
    double climb = Mth.clamp(height - middle().y, -0.9, 0.9);
    motion = new Vec3(motion.x, climb, motion.z);
    moveTo(middle().add(motion));
    face(motion, 25);
  }

  private static double approach(double from, double to, double step) {
    return from + Mth.clamp(to - from, -step, step);
  }

  private Vec3 outward(Entity vessel) {
    Vec3 out = middle().subtract(vessel.position()).multiply(1, 0, 1);
    return out.length() < 0.5 ? side : out.normalize();
  }

  /** Rises beside the hull rather than over its bow or stern, unless that takes too long. */
  private boolean isReadyToRise(Entity vessel, Vec3 out) {
    if (stateTicks < circleTicks + 35) {
      return false;
    }
    Vec3 bow = Vec3.directionFromRotation(0, vessel.getYRot());
    return vessel instanceof Player
        || Math.abs(out.dot(bow)) < 0.4
        || stateTicks > circleTicks + 200;
  }

  private void startRise(Entity vessel, Vec3 out) {
    List<Player> crew = new ArrayList<>();
    for (Player player : level().players()) {
      if (canHunt(player) && (player == vessel || Sea.vessel(player) == vessel)) {
        crew.add(player);
      }
    }
    if (!crew.isEmpty()) {
      prey = crew.get(random.nextInt(crew.size()));
    }
    side = out;
    Vec3 aboard =
        prey == null ? Vec3.ZERO : prey.position().subtract(vessel.position()).multiply(1, 0, 1);
    along = aboard.subtract(side.scale(aboard.dot(side)));
    strikes = 0;
    enter(State.RISE);
    playSound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 4, 0.5f);
  }

  /** A point beside the hull, this far out from it and this far above the water. */
  private Vec3 beside(Entity vessel, double out, double up) {
    Vec3 flat = vessel.position().add(along).add(side.scale(Sea.reach(vessel, side) + out));
    return new Vec3(flat.x, surface + up, flat.z);
  }

  /** How high the head stands, so that it looks down on whoever it hunts. */
  private double height() {
    return prey == null ? 4.5 : Mth.clamp(prey.getEyeY() - surface + 3, 4.5, 10);
  }

  private boolean glide(Vec3 goal, double speed) {
    Vec3 from = middle().add(drift);
    Vec3 to = goal.subtract(from);
    double step = Math.min(speed, to.length() * 0.3 + 0.02);
    motion = motion.lerp(to.normalize().scale(step), 0.3);
    moveTo(from.add(motion));
    return to.length() < 0.9;
  }

  private void rise(Entity vessel) {
    if (stateTicks == 1) {
      motion = motion.subtract(drift);
    }
    Vec3 goal =
        switch (leg) {
          case 0 -> beside(vessel, 2.2, -4);
          case 1 -> beside(vessel, 2.6, 2);
          default -> beside(vessel, STAND, height());
        };
    boolean there = glide(goal, 0.5);
    if (leg == 2) {
      facePrey();
    } else {
      face(motion, 25);
    }
    if (there && leg < 2) {
      leg++;
    } else if (there || stateTicks > 160) {
      enter(State.WATCH);
      playSound(SoundEvents.RAVAGER_ROAR, 4, 0.55f);
    }
  }

  private void watch(Entity vessel) {
    double sway = Math.sin(tickCount * 0.15) * 0.4;
    Vec3 across = new Vec3(-side.z, 0, side.x).scale(sway);
    boolean there = glide(beside(vessel, STAND, height()).add(across), 0.35);
    facePrey();
    if (prey == null || !canHunt(prey)) {
      enter(State.DIVE);
    } else if (stateTicks > 20 && there || stateTicks > 60) {
      enter(State.REAR);
      playSound(SoundEvents.ENDER_DRAGON_GROWL, 3, 1.5f);
    }
  }

  /** The warning: the head draws back with its jaws open. The last ticks no longer follow. */
  private void rear(Entity vessel) {
    glide(beside(vessel, 3.4, height() + 0.8), 0.3);
    if (stateTicks <= AIM_TICKS && prey != null) {
      aim = prey.getEyePosition().add(drift.scale(REAR_TICKS + STRIKE_TICKS - stateTicks));
    }
    face(aim.subtract(middle()), 15);
    if (stateTicks >= REAR_TICKS) {
      strikeFrom = middle();
      Vec3 way = aim.subtract(strikeFrom);
      double length = Math.min(Math.max(way.length() - 0.8, 0), STRIKE_REACH);
      aim = strikeFrom.add(way.normalize().scale(length));
      bitten = false;
      blocked = false;
      enter(State.STRIKE);
      playSound(SoundEvents.PHANTOM_SWOOP, 3, 0.5f);
    }
  }

  private void strike(ServerLevel level) {
    float progress = (float) stateTicks / STRIKE_TICKS;
    Vec3 next = strikeFrom.lerp(aim, progress * (2 - progress));
    motion = next.subtract(middle());
    moveTo(next);
    if (!bitten && !blocked) {
      bite(level);
    }
    if (stateTicks >= STRIKE_TICKS || bitten || blocked) {
      reelTicks = blocked ? BLOCKED_TICKS : bitten ? BITTEN_TICKS : MISSED_TICKS;
      enter(State.REEL);
      playSound(SoundEvents.EVOKER_FANGS_ATTACK, 2, 0.6f);
    }
  }

  /** The strike ends with the tick in which it meets someone, so nobody is struck twice. */
  private void bite(ServerLevel level) {
    AABB jaws = getBoundingBox().inflate(BITE);
    for (Player player : level.players()) {
      if (isPrey(player) && jaws.intersects(player.getBoundingBox())) {
        // Asked here because blockedByItem is not called when another mod handles the block.
        boolean guarded = player.isBlocking();
        if (doHurtTarget(level, player)) {
          bitten = true;
        } else if (guarded) {
          blocked = true;
        }
      }
    }
  }

  /** After a strike the head hangs over the deck, longest when a shield turned it. */
  private void reel() {
    motion = motion.scale(0.6);
    double sag = blocked ? 0.03 : 0;
    moveTo(middle().add(drift).add(0, -sag, 0));
    if (stateTicks >= reelTicks) {
      strikes++;
      motion = Vec3.ZERO;
      enter(strikes < STRIKES ? State.WATCH : State.DIVE);
    }
  }

  private void dive(Entity vessel) {
    if (glide(leg == 0 ? beside(vessel, 5, 3.5) : beside(vessel, 10, -4), 0.7) && leg++ == 1
        || stateTicks > 120) {
      swimHeight = middle().y - surface;
      swell = 0;
      circleTicks = 160 + random.nextInt(80);
      enter(State.CIRCLE);
    }
    face(motion.add(drift), 25);
  }

  private void leave(@Nullable Entity vessel) {
    Vec3 away = vessel == null ? Vec3.directionFromRotation(0, getYRot()) : outward(vessel);
    motion = motion.lerp(new Vec3(away.x * 0.5, stateTicks < 40 ? -0.35 : 0, away.z * 0.5), 0.15);
    moveTo(middle().add(motion));
    face(motion, 15);
    if (stateTicks > LEAVING_TICKS) {
      discard();
    }
  }

  private void facePrey() {
    if (prey != null) {
      face(prey.getEyePosition().subtract(middle()), 15);
    }
  }

  private void face(Vec3 way, float turnLimit) {
    if (way.lengthSqr() < 1.0E-4) {
      return;
    }
    float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
    setXRot(Mth.approachDegrees(getXRot(), pitch, turnLimit));
    if (way.horizontalDistance() > 0.05) {
      float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
      setYRot(Mth.approachDegrees(getYRot(), yaw, turnLimit));
      setYBodyRot(getYRot());
      setYHeadRot(getYRot());
    }
  }

  @Override
  public void die(DamageSource source) {
    super.die(source);
    if (!level().isClientSide()) {
      enter(State.LEAVE);
      motion = side.scale(0.1);
    }
  }

  /** Falls back from the vessel and sinks. */
  @Override
  protected void tickDeath() {
    deathTime++;
    if (level() instanceof ServerLevel level) {
      motion = isUnder() ? motion.lerp(new Vec3(0, -0.12, 0), 0.2) : motion.add(0, -0.05, 0);
      moveTo(middle().add(motion));
      setXRot(Mth.approachDegrees(getXRot(), 50, 3));
      if (deathTime >= SINKING_TICKS && !isRemoved()) {
        level.broadcastEntityEvent(this, (byte) 60);
        remove(RemovalReason.KILLED);
      }
    }
  }

  /** Throws what it drops onto the vessel, since what lands in the sea sinks out of reach. */
  @Override
  public @Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack stack, Vec3 offset) {
    ItemEntity item = super.spawnAtLocation(level, stack, offset);
    Entity vessel = vessel();
    if (item != null && vessel != null) {
      Double water = Sea.surface(level, item.position());
      if (water != null && item.getY() < water) {
        item.setPos(item.getX(), water + 0.2, item.getZ());
      }
      Vec3 way = vessel.position().add(0, 0.6, 0).subtract(item.position());
      double toss = Mth.clamp(way.y / 22 + 0.8, 0.5, 1.2);
      // Flies the arc as an item does, to learn how long it is in the air and how far it carries.
      int ticks = 0;
      double height = 0;
      double carry = 0;
      double drag = 1;
      for (double rise = toss; rise > 0 || height > way.y; rise *= 0.98) {
        rise -= item.getGravity();
        height += rise;
        carry += drag;
        drag *= 0.98;
        ticks++;
      }
      // It then slides along the deck, where friction joins the drag.
      double friction = 0.6;
      carry += drag * friction / (1 - friction * 0.98);
      Vec3 flat = way.add(drift.scale(ticks)).scale(1 / carry);
      double spread = 0.005;
      item.setDeltaMovement(
          flat.x + random.nextGaussian() * spread, toss, flat.z + random.nextGaussian() * spread);
    }
    return item;
  }

  @Override
  public void travel(Vec3 input) {}

  @Override
  protected void pushEntities() {}

  @Override
  public boolean isPushable() {
    return false;
  }

  @Override
  public void knockback(double power, double x, double z) {}

  @Override
  public void thunderHit(ServerLevel level, LightningBolt bolt) {}

  @Override
  public boolean canBreatheUnderwater() {
    return true;
  }

  @Override
  public boolean requiresCustomPersistence() {
    return true;
  }

  /** A hunt is never kept. {@link Sea} ends one whose waters stand still, for all have left. */
  @Override
  public boolean shouldBeSaved() {
    return false;
  }

  @Override
  public boolean canUsePortal(boolean ignorePassenger) {
    return false;
  }

  @Override
  public boolean shouldRenderAtSqrDistance(double distance) {
    return distance < 160 * 160;
  }

  @Override
  protected SoundEvent getAmbientSound() {
    return SoundEvents.ELDER_GUARDIAN_AMBIENT;
  }

  @Override
  protected SoundEvent getHurtSound(DamageSource source) {
    return SoundEvents.ELDER_GUARDIAN_HURT;
  }

  @Override
  protected SoundEvent getDeathSound() {
    return SoundEvents.ELDER_GUARDIAN_DEATH;
  }

  @Override
  protected float getSoundVolume() {
    return 3;
  }

  @Override
  public float getVoicePitch() {
    return 0.6f + random.nextFloat() * 0.1f;
  }
}
