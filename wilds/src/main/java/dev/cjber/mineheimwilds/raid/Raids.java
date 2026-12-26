package dev.cjber.mineheimwilds.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Progress;
import dev.cjber.mineheimwilds.Tier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Decides at nightfall whether raiders come, and keeps the raids under way with the world. */
public final class Raids extends SavedData {
  static final GameRule<Boolean> RULE =
      GameRuleBuilder.forBoolean(true)
          .category(GameRuleCategory.SPAWNING)
          .buildAndRegister(MineheimWilds.id("raids"));

  /** A bed counts as home within this many blocks across, and half as many up or down. */
  static final int HOME = 32;

  /** After a night without raiders. No two nights running, this makes one night in five. */
  private static final float CHANCE = 0.25F;

  private static final int DAY = 24000;

  // The first wave comes 300 ticks after dusk, as the sun stops burning the undead.
  private static final int DUSK = 12250;
  private static final int LATE = 14000;

  // A player can lie down from here on when it rains.
  private static final int EARLIEST_BEDTIME = 12000;
  private static final int TOO_LATE = 18000;

  private static final Codec<Raids> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  Codec.LONG.fieldOf("last_night").forGetter(raids -> raids.lastNight),
                  Codec.LONG.fieldOf("last_raid").forGetter(raids -> raids.lastRaid),
                  Raid.CODEC.listOf().fieldOf("raids").forGetter(raids -> raids.active))
              .apply(instance, Raids::new));

  static final SavedDataType<Raids> TYPE =
      new SavedDataType<>(
          MineheimWilds.id("raids"), Raids::new, CODEC, DataFixTypes.SAVED_DATA_MAP_INDEX);

  private final List<Raid> active = new ArrayList<>();
  private final List<Entity> leftBehind = new ArrayList<>();
  private long lastNight = Long.MIN_VALUE;
  private long lastRaid = Long.MIN_VALUE;

  Raids() {}

  private Raids(long lastNight, long lastRaid, List<Raid> active) {
    this.lastNight = lastNight;
    this.lastRaid = lastRaid;
    this.active.addAll(active);
  }

  static Raids get(MinecraftServer server) {
    return server.overworld().getDataStorage().computeIfAbsent(TYPE);
  }

  public static void register() {
    RaidMobs.register();
    RaidKind.register();
    CommandRegistrationCallback.EVENT.register(RaidCommand::register);
    ServerTickEvents.END_LEVEL_TICK.register(level -> {
      if (level.dimension() == Level.OVERWORLD) {
        get(level.getServer()).tick(level);
      }
    });
    ServerEntityEvents.ENTITY_LOAD.register(Raids::onLoad);
    ServerEntityEvents.ENTITY_UNLOAD.register(Raids::onUnload);
    EntitySleepEvents.ALLOW_SLEEPING.register(Raids::keepAwake);
  }

  List<Raid> active() {
    return active;
  }

  /** Starts a raid unless there is one here already or raiders have no way to the place. */
  boolean start(ServerLevel level, Tier tier, BlockPos home) {
    RaidKind kind = RaidKind.of(tier);
    if (kind == null
        || level.getDifficulty() == Difficulty.PEACEFUL
        || active.stream().anyMatch(raid -> raid.home.closerThan(home, Raid.RANGE))) {
      return false;
    }
    List<ServerPlayer> players =
        level.getPlayers(player ->
            player.isAlive()
                && !player.isSpectator()
                && player.blockPosition().closerThan(home, Raid.RANGE));
    if (players.isEmpty()) {
      return false;
    }
    float side = level.getRandom().nextFloat() * (float) (Math.PI * 2);
    BlockPos muster = Muster.find(level, players, side, Muster.REACH).orElse(null);
    if (muster == null) {
      return false;
    }
    float angle = (float) Math.atan2(muster.getZ() - home.getZ(), muster.getX() - home.getX());
    long clock = level.getOverworldClockTime();
    Raid raid = new Raid(tier, home, clock, angle);
    active.add(raid);
    came(Math.floorDiv(clock, DAY));
    for (ServerPlayer player : level.getPlayers(Player::isSleeping)) {
      player.stopSleepInBed(true, true);
    }
    raid.warn(level, kind);
    return true;
  }

  /** Ends every raid without a reward and says how many there were. */
  int stop(ServerLevel level) {
    int stopped = active.size();
    active.forEach(raid -> raid.end(level));
    active.clear();
    setDirty();
    return stopped;
  }

  /** Whether raiders come this night. It is asked once a night, the first time somebody is home. */
  boolean raidersCome(long night, RandomSource random) {
    lastNight = night;
    setDirty();
    return lastRaid != night && lastRaid != night - 1 && random.nextFloat() < CHANCE;
  }

  /** Remembers the night of a raid, so that the next one is quiet. */
  void came(long night) {
    lastRaid = night;
    setDirty();
  }

  /** The bed a player is at home at, if any. */
  static Optional<BlockPos> home(ServerPlayer player) {
    ServerPlayer.RespawnConfig respawn = player.getRespawnConfig();
    if (respawn == null
        || respawn.respawnData().dimension() != Level.OVERWORLD
        || player.level().dimension() != Level.OVERWORLD) {
      return Optional.empty();
    }
    BlockPos bed = respawn.respawnData().pos();
    double across = Math.hypot(player.getX() - bed.getX(), player.getZ() - bed.getZ());
    if (across > HOME || Math.abs(player.getY() - bed.getY()) > HOME / 2) {
      return Optional.empty();
    }
    return respawn.forced() || player.level().getBlockState(bed).getBlock() instanceof BedBlock
        ? Optional.of(bed)
        : Optional.empty();
  }

  void nightfall(ServerLevel level) {
    long clock = level.getOverworldClockTime();
    long night = Math.floorDiv(clock, DAY);
    if (night == lastNight
        || level.getDifficulty() == Difficulty.PEACEFUL
        || !level.getGameRules().get(RULE)
        || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) {
      return;
    }
    Progress progress = Progress.get(level.getServer());
    List<Tier> beaten =
        Arrays.stream(Tier.values())
            .filter(tier -> progress.defeated(tier) && RaidKind.of(tier) != null)
            .toList();
    List<BlockPos> homes =
        level.players().stream()
            .filter(player -> player.isAlive() && !player.isCreative() && !player.isSpectator())
            .flatMap(player -> home(player).stream())
            .toList();
    if (beaten.isEmpty() || homes.isEmpty() || !raidersCome(night, level.getRandom())) {
      return;
    }
    Tier tier = beaten.get(level.getRandom().nextInt(beaten.size()));
    // Beds close together share a raid, since the second one finds the first under way.
    homes.forEach(home -> start(level, tier, home));
  }

  private void tick(ServerLevel level) {
    leftBehind.stream()
        .filter(entity -> !entity.isRemoved())
        .forEach(entity -> RaidMobs.vanish((ServerLevel) entity.level(), entity));
    leftBehind.clear();
    long time = Math.floorMod(level.getOverworldClockTime(), DAY);
    if (time >= DUSK && time < LATE) {
      nightfall(level);
    }
    if (!active.isEmpty()) {
      setDirty();
      active.removeIf(raid -> {
        boolean over = raid.tick(level);
        if (over) {
          raid.end(level);
        }
        return over;
      });
    }
  }

  private @Nullable Raid find(UUID id) {
    return active.stream().filter(raid -> raid.id.equals(id)).findFirst().orElse(null);
  }

  private static void onLoad(Entity entity, ServerLevel level) {
    UUID id = RaidMobs.raid(entity);
    if (id == null) {
      return;
    }
    Raids raids = get(level.getServer());
    Raid raid = raids.find(id);
    if (raid == null || level.dimension() != Level.OVERWORLD || !(entity instanceof Mob mob)) {
      // An entity cannot be taken away while it is being added.
      raids.leftBehind.add(entity);
      return;
    }
    raid.raiders.add(mob.getUUID());
    RaidMobs.prepare(mob);
  }

  private static void onUnload(Entity entity, ServerLevel level) {
    UUID id = RaidMobs.raid(entity);
    Entity.RemovalReason reason = entity.getRemovalReason();
    if (id != null && reason != null && reason.shouldDestroy()) {
      Raid raid = get(level.getServer()).find(id);
      if (raid != null) {
        raid.raiders.remove(entity.getUUID());
      }
    }
  }

  private static Player.@Nullable BedSleepingProblem keepAwake(Player player, BlockPos bed) {
    if (!(player.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
      return null;
    }
    Raids raids = get(level.getServer());
    long time = Math.floorMod(level.getOverworldClockTime(), DAY);
    if (time >= EARLIEST_BEDTIME && time < TOO_LATE) {
      // Nobody sleeps past the raiders by going to bed before they have made up their minds.
      raids.nightfall(level);
    }
    return raids.active.isEmpty()
        ? null
        : new Player.BedSleepingProblem(Component.translatable("raid.mineheim_wilds.no_sleep"));
  }
}
