package dev.cjber.mineheimwilds.boss;

import dev.cjber.mineheimwilds.Boss;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.journey.Journey;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What the five bosses share: they fight with a list of moves, each announced by an animation and a
 * sound, stay near home, grow stronger with more players, and leave a spoil for each of them.
 */
public abstract class BossMob extends Monster {
  /** Hazards of the land, which would otherwise win the fight for a player who just waits. */
  private static final TagKey<DamageType> IGNORED =
      TagKey.create(Registries.DAMAGE_TYPE, MineheimWilds.id("bosses_ignore"));

  private static final EntityDataAccessor<Byte> MOVE =
      SynchedEntityData.defineId(BossMob.class, EntityDataSerializers.BYTE);
  private static final int FAST_BIT = 64;

  /** Below half health it hurries, but never past the time it takes to raise a shield. */
  static final float FAST_PACE = 1.1F;

  /**
   * The ticks of a move between two hits on the same player. At the fast pace they outlast the ten
   * game ticks during which a hit protects from another.
   */
  static final int HIT_GAP = 13;

  /** How much more damage each extra player has to do. */
  private static final float CROWD_TOUGHNESS = 0.4F;

  private static final int SPOILS_EACH = 3;

  static final double LEASH = 64;
  private static final double NOTICE = 24;
  private static final double TAKES_PART = 40;
  private static final int LEASH_TICKS = 600;
  private static final int GIVE_UP_TICKS = 500;
  private static final int WALK_HOME_TICKS = 400;
  private static final int HEAL_TICKS = 200;

  /** How long the fallen body stays, for the client's collapse. */
  public static final int DYING_TICKS = 50;

  /** It follows its target until this many game ticks before the strike: time for a step aside. */
  private static final int AIM_LOCK = 8;

  private final Boss boss;
  private final List<Move> moves;
  final ServerBossEvent bar;

  /** Runs on the client while a move plays. */
  public final AnimationState moveAnimation = new AnimationState();

  private @Nullable BlockPos home;
  private final Set<UUID> fighters = new HashSet<>();
  private boolean raged;
  private boolean returning;
  private long lastSeen;

  private @Nullable Move move;
  private float pace = 1;
  private float progress;
  private int rest;
  private final Map<Move, Integer> readyAt = new HashMap<>();
  private @Nullable Move last;
  private Vec3 aim = Vec3.ZERO;
  private final Set<UUID> struck = new HashSet<>();

  private Vec3 flight = Vec3.ZERO;
  private int landsAt;

  private boolean reachable = true;
  private int stalled;
  private int walkingHome;
  private Vec3 stuckCheck = Vec3.ZERO;

  /**
   * @param moves its moves: first the roar, which it gives when it appears, and again when it falls
   *     below half health
   */
  protected BossMob(
      EntityType<? extends BossMob> type,
      Level level,
      Boss boss,
      BossEvent.BossBarColor color,
      List<Move> moves) {
    super(type, level);
    this.boss = boss;
    this.moves = moves;
    this.xpReward = 100;
    this.bar =
        new ServerBossEvent(
            Mth.createInsecureUUID(random),
            type.getDescription(),
            color,
            BossEvent.BossBarOverlay.PROGRESS);
  }

  @Override
  protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
  }

  /** Leaves let it through and small hazards do not hurt it, so neither turns it from its way. */
  @Override
  public float getPathfindingMalus(PathType type) {
    return switch (type) {
      case LEAVES,
          WATER,
          WATER_BORDER,
          FIRE,
          FIRE_IN_NEIGHBOR,
          DAMAGING,
          DAMAGING_IN_NEIGHBOR,
          POWDER_SNOW,
          BIG_MOBS_CLOSE_TO_DANGER ->
          0;
      default -> super.getPathfindingMalus(type);
    };
  }

  /** One tick of a move: it strikes when the tick reaches the end of the wind up. */
  protected abstract void act(ServerLevel level, Move move, int tick);

  protected double walkSpeed() {
    return fast() ? 1.2 : 1;
  }

  /** Stands and watches its target between moves. */
  protected void pause(LivingEntity target) {
    navigation.stop();
    face(target.position(), 8);
  }

  public Boss boss() {
    return boss;
  }

  public List<Move> moves() {
    return moves;
  }

  /** The words under its name, such as "the Old Stag". */
  public Component epithet() {
    return Component.translatable("entity.mineheim_wilds." + boss.id() + ".title");
  }

  // Being called up

  /** Makes this the place the boss guards, and announces it. */
  void rise(ServerLevel level, BlockPos home) {
    this.home = home.immutable();
    lastSeen = level.getGameTime();
    begin(moves.get(0));
    for (ServerPlayer player : level.players()) {
      if (near(player)) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(epithet()));
        player.connection.send(new ClientboundSetTitleTextPacket(getName()));
      }
    }
  }

  public BlockPos home() {
    return home == null ? blockPosition() : home;
  }

  // The fight

  @Override
  protected void customServerAiStep(ServerLevel level) {
    super.customServerAiStep(level);
    if (home == null) {
      rise(level, blockPosition());
    }
    if (tickCount % 10 == 0) {
      watch(level);
    }
    if (move != null) {
      play(level);
      return;
    }
    if (returning) {
      walkHome();
      return;
    }
    LivingEntity target = getTarget();
    if (target == null || !valid(target)) {
      setTarget(null);
      stalled = 0;
      if (tickCount % 20 == 0 && !home().closerToCenterThan(position(), 8)) {
        navigation.moveTo(home().getX() + 0.5, home().getY(), home().getZ() + 0.5, 0.6);
      }
      return;
    }
    if (!raged && fast()) {
      raged = true;
      begin(moves.get(0));
      return;
    }
    fight(level, target);
  }

  private void fight(ServerLevel level, LivingEntity target) {
    if (tickCount % 10 == 0) {
      findWay(target);
    }
    stalled = reachable ? Math.max(0, stalled - 1) : stalled + 1;
    if (stalled > GIVE_UP_TICKS) {
      goBack();
      return;
    }
    getLookControl().setLookAt(target, 30, 30);
    if (rest > 0) {
      rest--;
      pause(target);
      return;
    }
    Move next = choose(level.getRandom(), target);
    if (next != null) {
      begin(next);
    } else if (reach(target) < 1.5 && hasLineOfSight(target)) {
      pause(target);
    }
  }

  /** Walks to the target, and learns whether it can get there at all. */
  private void findWay(LivingEntity target) {
    Path path = navigation.createPath(target, 1);
    if (path != null || onGround()) {
      boolean stuck = navigation.isInProgress() && position().distanceToSqr(stuckCheck) < 0.01;
      reachable = path != null && path.canReach() && !stuck;
    }
    stuckCheck = position();
    if (rest == 0) {
      navigation.moveTo(path, walkSpeed());
    }
  }

  private @Nullable Move choose(RandomSource random, LivingEntity target) {
    double distance = reach(target);
    double up = target.getY() - getY();
    boolean open =
        up > -2.5
            && up < getBbHeight() + 0.5
            && (reachable || distance < 4)
            && hasLineOfSight(target);
    List<Move> fitting =
        moves.stream()
            .filter(m -> m.weight() > 0 && distance >= m.near() && distance <= m.far())
            .filter(m -> m.reaches() || open)
            .filter(m -> readyAt.getOrDefault(m, 0) <= tickCount && usable(m, target))
            .toList();
    if (fitting.size() > 1) {
      fitting = fitting.stream().filter(m -> m != last).toList();
    }
    int total = fitting.stream().mapToInt(Move::weight).sum();
    int roll = total == 0 ? 0 : random.nextInt(total);
    for (Move m : fitting) {
      roll -= m.weight();
      if (roll < 0) {
        return m;
      }
    }
    return null;
  }

  /** A last say on whether a move makes sense now. */
  protected boolean usable(Move move, LivingEntity target) {
    return true;
  }

  /** The gap between the middle of the boss and the edge of the target. */
  protected double reach(Entity target) {
    return target.position().subtract(position()).horizontalDistance() - target.getBbWidth() / 2;
  }

  protected void begin(Move next) {
    move = next;
    last = next;
    pace = fast() ? FAST_PACE : 1;
    progress = 0;
    struck.clear();
    navigation.stop();
    LivingEntity target = getTarget();
    aim = target == null ? position().add(getLookAngle().scale(4)) : target.position();
    cool(next);
    entityData.set(MOVE, (byte) (moves.indexOf(next) + 1 + (pace > 1 ? FAST_BIT : 0)));
    level().playSound(null, getX(), getY(), getZ(), next.cue(), getSoundSource(), 3, next.pitch());
  }

  /** The whole cooldown of a move counts from now. */
  protected void cool(Move used) {
    readyAt.put(used, tickCount + used.cooldown());
  }

  private void play(ServerLevel level) {
    float before = progress;
    progress += pace;
    for (int tick = (int) before + 1; tick <= (int) progress && move != null; tick++) {
      Move playing = move;
      LivingEntity target = getTarget();
      if (tick <= playing.windUp() - AIM_LOCK * pace && target != null) {
        aim = target.position();
      }
      if (tick <= playing.windUp()) {
        face(aim, 14);
      }
      act(level, playing, tick);
      if (move == playing && tick >= playing.length()) {
        rest = fast() ? playing.rest() / 2 : playing.rest();
        stop();
      }
    }
  }

  private void stop() {
    move = null;
    entityData.set(MOVE, (byte) 0);
  }

  protected void face(Vec3 at, float turn) {
    double x = at.x - getX();
    double z = at.z - getZ();
    if (x * x + z * z > 0.01) {
      float wanted = (float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90;
      setYRot(Mth.approachDegrees(yRotO, wanted, turn));
      yBodyRot = getYRot();
      yHeadRot = getYRot();
    }
  }

  /** Below half health it moves and strikes faster. */
  public boolean fast() {
    return getHealth() < getMaxHealth() / 2;
  }

  /** Where the target stood when the boss committed to its strike. */
  protected Vec3 aim() {
    return aim;
  }

  /** The way the boss faces, along the ground. */
  protected Vec3 ahead() {
    return Vec3.directionFromRotation(0, getYRot());
  }

  protected Vec3 ahead(double distance) {
    return position().add(ahead().scale(distance));
  }

  protected void noise(SoundEvent sound, float volume, float pitch) {
    level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch);
  }

  protected void dust(ServerLevel level, Vec3 at, double spread, int count) {
    double y = Ground.below(level, at.x, at.y + 1, at.z);
    BlockState ground = level.getBlockState(BlockPos.containing(at.x, y - 0.1, at.z));
    level.sendParticles(
        new BlockParticleOption(ParticleTypes.BLOCK, ground),
        at.x,
        y + 0.1,
        at.z,
        count,
        spread,
        0.1,
        spread,
        0.3);
  }

  /** Whether it can leap at a target that is less than this much higher. */
  protected boolean canLeap(LivingEntity target, double height) {
    return onGround() && target.getY() - getY() < height;
  }

  /**
   * One tick of a leap at the place it aimed for.
   *
   * @return whether it has come down
   */
  protected boolean leap(boolean start) {
    if (start) {
      // It comes down in front of its target, where a shield can meet it.
      Vec3 way = aim.subtract(position());
      way = way.subtract(way.horizontal().normalize().scale(1.4));
      double ticks = 14 + Math.max(0, way.y);
      // Each tick a fall adds 0.08 and then loses a fiftieth of its speed, down to 3.92 at most.
      double drag = (1 - Math.pow(0.98, ticks)) / 0.02;
      double up = (way.y + 3.92 * ticks) / drag - 3.92;
      flight = way.horizontal().scale(1 / ticks);
      landsAt = tickCount + (int) ticks;
      setDeltaMovement(flight.x, up, flight.z);
      return false;
    }
    if (tickCount <= landsAt) {
      setDeltaMovement(flight.x, getDeltaMovement().y, flight.z);
    }
    return tickCount > landsAt - 8 && (onGround() || isInWater());
  }

  // Hitting

  /** Hits everyone in a slice in front of the boss that it can see. Returns whether it hit. */
  protected boolean swing(
      ServerLevel level, double reach, double degrees, float damage, double push) {
    double least = Math.cos(degrees * Mth.DEG_TO_RAD);
    Vec3 ahead = ahead();
    boolean hit = false;
    for (LivingEntity foe : foes(level, position(), reach)) {
      Vec3 to = foe.position().subtract(position()).horizontal();
      boolean inside = to.length() < getBbWidth() / 2 + foe.getBbWidth() / 2;
      if ((inside || to.normalize().dot(ahead) >= least) && hasLineOfSight(foe)) {
        hit |= strike(level, foe, this, damage, push);
      }
    }
    return hit;
  }

  /** Hits everyone on the ground around a point. */
  protected void slam(ServerLevel level, Vec3 centre, double radius, float damage, double push) {
    for (LivingEntity foe : foes(level, centre, radius)) {
      if (hasLineOfSight(foe)) {
        strike(level, foe, this, damage, push);
      }
    }
  }

  /** Hits everyone on a line in front of the boss, such as under a falling trunk. */
  protected void line(
      ServerLevel level, double length, double halfWidth, float damage, double push) {
    Vec3 ahead = ahead();
    for (LivingEntity foe : foes(level, position(), length)) {
      Vec3 to = foe.position().subtract(position()).horizontal();
      double along = to.dot(ahead);
      double aside = to.subtract(ahead.scale(along)).length() - foe.getBbWidth() / 2;
      if (along > 0 && aside <= halfWidth && hasLineOfSight(foe)) {
        strike(level, foe, this, damage, push);
      }
    }
  }

  /** Hits everyone the boss runs into, once each move. */
  protected void trample(ServerLevel level, double margin, float damage, double push) {
    for (LivingEntity foe :
        level.getEntitiesOfClass(
            LivingEntity.class, getBoundingBox().inflate(margin, 0.2, margin), this::foe)) {
      if (struck.add(foe.getUUID())) {
        strike(level, foe, this, damage, push);
      }
    }
  }

  /** The foes within a distance along the ground, from a little below it to the boss's height. */
  List<LivingEntity> foes(ServerLevel level, Vec3 centre, double radius) {
    return level.getEntitiesOfClass(
        LivingEntity.class,
        getDimensions(getPose())
            .makeBoundingBox(centre)
            .inflate(radius + 1, 0, radius + 1)
            .expandTowards(0, -2.5, 0),
        e ->
            foe(e)
                && e.position().subtract(centre).horizontalDistance() - e.getBbWidth() / 2
                    <= radius);
  }

  /** Whether the boss's blows count for someone: animals nearby are left in peace. */
  private boolean foe(LivingEntity entity) {
    if (entity == this || !entity.isAlive()) {
      return false;
    }
    return entity == getTarget()
        || (entity instanceof Player && valid(entity))
        || (entity instanceof Mob mob && mob.getTarget() == this);
  }

  /** One blow. A shield raised towards its source stops it, and the push with it. */
  boolean strike(ServerLevel level, LivingEntity foe, Entity source, float damage, double push) {
    DamageSource blow =
        new DamageSource(level.registryAccess().getOrThrow(DamageTypes.MOB_ATTACK), source, this);
    if (foe == getTarget()) {
      stalled = 0;
    }
    if (!foe.hurtServer(level, blow, damage)) {
      return false;
    }
    if (push > 0) {
      foe.knockback(push, source.getX() - foe.getX(), source.getZ() - foe.getZ());
      foe.hurtMarked = true;
    }
    return true;
  }

  // Who it fights, and for how long

  private boolean valid(LivingEntity entity) {
    return entity.isAlive()
        && !entity.isRemoved()
        && entity.level() == level()
        && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(entity)
        && canAttack(entity)
        && near(entity);
  }

  private boolean near(LivingEntity entity) {
    return distanceToSqr(entity) < LEASH * LEASH;
  }

  private void watch(ServerLevel level) {
    bar.setName(getDisplayName());
    bar.setProgress(getHealth() / getMaxHealth());
    for (ServerPlayer player : PlayerLookup.tracking(this)) {
      if (near(player)) {
        bar.addPlayer(player);
      } else {
        bar.removePlayer(player);
      }
    }
    boolean seen =
        level.players().stream()
            .anyMatch(player -> near(player) && player.isAlive() && !player.isSpectator());
    if (seen || getTarget() != null) {
      lastSeen = level.getGameTime();
    }
    if (returning) {
      return;
    }
    pickTarget(level);
    if (getTarget() != null) {
      for (ServerPlayer player : level.players()) {
        if (valid(player) && player.distanceToSqr(this) < TAKES_PART * TAKES_PART) {
          fighters.add(player.getUUID());
        }
      }
    }
    // Along the ground: a cave right under the altar is not far from it.
    boolean astray = position().subtract(Vec3.atCenterOf(home())).horizontalDistance() > LEASH;
    if (astray || level.getGameTime() - lastSeen >= LEASH_TICKS) {
      goBack();
    }
  }

  private void pickTarget(ServerLevel level) {
    LivingEntity current = getTarget();
    double notice = current == null && getHealth() == getMaxHealth() ? NOTICE : LEASH;
    LivingEntity best =
        level.players().stream()
            .filter(this::valid)
            .filter(player -> player.distanceToSqr(this) < notice * notice)
            // It does not turn from one player to another over a few steps.
            .min(
                Comparator.comparingDouble(
                    player -> player.distanceToSqr(this) * (player == current ? 0.5 : 1)))
            .orElse(null);
    if (best == null) {
      LivingEntity attacker = getLastHurtByMob();
      best = current == null ? attacker : current;
    }
    setTarget(best != null && valid(best) ? best : null);
  }

  private void goBack() {
    returning = true;
    walkingHome = 0;
    setTarget(null);
  }

  /** On its way home nothing hurts it, so that nobody wins by leading it around. */
  private void walkHome() {
    BlockPos home = home();
    heal(getMaxHealth() / HEAL_TICKS);
    if (walkingHome++ % 20 == 0) {
      navigation.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.2);
    }
    if (walkingHome > WALK_HOME_TICKS
        && !Bosses.place((ServerLevel) level(), this, home, Vec3.atCenterOf(home))) {
      // A ring that was built shut must not keep it on its way, where nothing can hurt it.
      teleportTo(
          home.getX() + 0.5,
          Ground.below(level(), home.getX() + 0.5, home.getY() + 1, home.getZ() + 0.5),
          home.getZ() + 0.5);
    }
    if (home.closerToCenterThan(position(), 5) && getHealth() >= getMaxHealth()) {
      navigation.stop();
      returning = false;
      raged = false;
      stalled = 0;
      fighters.clear();
      setLastHurtByMob(null);
      lastSeen = level().getGameTime();
    }
  }

  /** Whether it has given up the fight and is walking home. */
  public boolean returning() {
    return returning;
  }

  /** The players who took part in this fight, at least one. */
  int crowd() {
    return Math.max(1, fighters.size());
  }

  @Override
  public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
    if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
      return super.isInvulnerableTo(level, source);
    }
    return returning || source.is(IGNORED) || super.isInvulnerableTo(level, source);
  }

  @Override
  public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
    if (!super.hurtServer(level, source, damage)) {
      return false;
    }
    if (source.getEntity() instanceof Player player && valid(player)) {
      fighters.add(player.getUUID());
    }
    return true;
  }

  /**
   * Each extra player makes it tougher. More health would do the same, but the game allows no more
   * than 1024. Armor and enchantments count before this.
   */
  @Override
  protected float getDamageAfterMagicAbsorb(DamageSource source, float damage) {
    float hurt = super.getDamageAfterMagicAbsorb(source, damage);
    return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
        ? hurt
        : hurt / (1 + CROWD_TOUGHNESS * (crowd() - 1));
  }

  // Death

  @Override
  public void die(DamageSource source) {
    if (!dead && !isRemoved() && level() instanceof ServerLevel level) {
      stop();
      leaveSpoils(level);
      Progress.get(level.getServer()).markDefeated(boss.tier());
      Component news = Component.translatable("mineheim_wilds.boss.fallen", getName(), epithet());
      for (ServerPlayer player : level.players()) {
        if (near(player)) {
          player.sendSystemMessage(news);
        }
      }
      bar.removeAllPlayers();
    }
    super.die(source);
  }

  private void leaveSpoils(ServerLevel level) {
    leave(level, new ItemStack(boss.spoil(), SPOILS_EACH * crowd()));
    leave(level, new ItemStack(Journey.trophy(boss)));
  }

  private void leave(ServerLevel level, ItemStack stack) {
    ItemEntity item = spawnAtLocation(level, stack);
    if (item != null) {
      item.setUnlimitedLifetime();
      item.setInvulnerable(true);
    }
  }

  @Override
  protected void tickDeath() {
    deathTime++;
    if (deathTime >= DYING_TICKS && !level().isClientSide() && !isRemoved()) {
      level().broadcastEntityEvent(this, (byte) 60);
      remove(RemovalReason.KILLED);
    }
  }

  /** The bar goes with the boss: when either is unloaded, far away or in another dimension. */
  @Override
  public void stopSeenByPlayer(ServerPlayer player) {
    super.stopSeenByPlayer(player);
    bar.removePlayer(player);
  }

  // Saving

  @Override
  protected void defineSynchedData(SynchedEntityData.Builder entityData) {
    super.defineSynchedData(entityData);
    entityData.define(MOVE, (byte) 0);
  }

  @Override
  public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
    super.onSyncedDataUpdated(accessor);
    if (MOVE.equals(accessor) && level().isClientSide()) {
      if (move() == null) {
        moveAnimation.stop();
      } else {
        moveAnimation.start(tickCount);
      }
    }
  }

  /** The move it is making, on both sides. */
  public @Nullable Move move() {
    int index = (entityData.get(MOVE) & (FAST_BIT - 1)) - 1;
    return index < 0 ? null : moves.get(index);
  }

  /** How much faster than calm the move plays. */
  public float pace() {
    return (entityData.get(MOVE) & FAST_BIT) == 0 ? 1 : FAST_PACE;
  }

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {
    super.addAdditionalSaveData(output);
    output.storeNullable("home", BlockPos.CODEC, home);
    output.store("fighters", UUIDUtil.CODEC.listOf(), List.copyOf(fighters));
    output.putBoolean("raged", raged);
    output.putBoolean("returning", returning);
    output.putLong("last_seen", lastSeen);
  }

  @Override
  protected void readAdditionalSaveData(ValueInput input) {
    super.readAdditionalSaveData(input);
    home = input.read("home", BlockPos.CODEC).orElse(null);
    fighters.clear();
    input.read("fighters", UUIDUtil.CODEC.listOf()).ifPresent(fighters::addAll);
    raged = input.getBooleanOr("raged", false);
    returning = input.getBooleanOr("returning", false);
    lastSeen = input.getLongOr("last_seen", 0);
  }

  // A big body in a world of small things

  @Override
  public void checkDespawn() {
    // A boss stays until it is defeated, on peaceful too.
  }

  @Override
  public boolean removeWhenFarAway(double distance) {
    return false;
  }

  @Override
  public void makeStuckInBlock(BlockState state, Vec3 slowdown) {
    // Webs, bushes and powder snow do not hold it.
  }

  @Override
  public boolean canUsePortal(boolean ignorePassenger) {
    return false;
  }

  @Override
  protected boolean canRide(Entity vehicle) {
    return false;
  }

  @Override
  public boolean isPushable() {
    return false;
  }

  @Override
  public boolean isPushedByFluid() {
    return false;
  }

  @Override
  public boolean canBreatheUnderwater() {
    return true;
  }

  @Override
  protected float getSoundVolume() {
    return 2;
  }

  @Override
  protected BodyRotationControl createBodyControl() {
    return new BodyRotationControl(this) {
      @Override
      public void clientTick() {
        // It strikes where its body points, so the body never lags behind.
        yBodyRot = getYRot();
        yHeadRot = Mth.rotateIfNecessary(yHeadRot, yBodyRot, 50);
      }
    };
  }
}
