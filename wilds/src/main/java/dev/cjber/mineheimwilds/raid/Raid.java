package dev.cjber.mineheimwilds.raid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Tier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

/** One raid on one home, from the horn until its last wave falls, the sun rises or all are gone. */
final class Raid {
  /** From the horn to the first wave. */
  static final int WARNING = 300;

  static final int PAUSE = 160;

  /** Between two looks for a way to the players. */
  private static final int RETRY = 40;

  /** How long a raid lasts with nobody at home, or with no way there. */
  static final int GIVE_UP = 1200;

  /** How far from the home a player still belongs to the fight. */
  static final int RANGE = 64;

  /** Raiders still alive after this long are easy to find. */
  static final int STRAGGLING = 1200;

  /**
   * A raider that gets nowhere for this long, and does not see its foe, is stuck. A wooden door
   * takes less than half of it, so nobody breaking one or waiting behind them is.
   */
  static final int STUCK = 600;

  private static final int DAY = 24000;
  private static final int MOST_PLAYERS_COUNTED = 5;

  static final Codec<Raid> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  UUIDUtil.CODEC.fieldOf("id").forGetter(raid -> raid.id),
                  Tier.CODEC.fieldOf("tier").forGetter(raid -> raid.tier),
                  BlockPos.CODEC.fieldOf("home").forGetter(raid -> raid.home),
                  Codec.LONG.fieldOf("started").forGetter(raid -> raid.started),
                  Codec.FLOAT.fieldOf("angle").forGetter(raid -> raid.angle),
                  Codec.INT.fieldOf("wave").forGetter(raid -> raid.wave),
                  Codec.INT.fieldOf("wave_size").forGetter(raid -> raid.waveSize),
                  Codec.INT.fieldOf("pause").forGetter(raid -> raid.pause),
                  Codec.INT.fieldOf("age").forGetter(raid -> raid.age),
                  Codec.INT.fieldOf("deserted").forGetter(raid -> raid.deserted),
                  UUIDUtil.CODEC
                      .listOf()
                      .fieldOf("raiders")
                      .forGetter(raid -> List.copyOf(raid.raiders)))
              .apply(instance, Raid::new));

  final UUID id;
  final Tier tier;
  final BlockPos home;

  /** The raiders still to be beaten in this wave. */
  final Set<UUID> raiders = new HashSet<>();

  private final long started;

  /** The side the next wave comes from. */
  private float angle;

  int wave;
  private int waveSize;

  /** Ticks until the next wave, or 0 while one is being fought. */
  private int pause;

  /** Ticks since the wave came, or since the last one fell. */
  private int age;

  private int deserted;
  private Set<UUID> missing = Set.of();
  private final Map<UUID, Halt> halts = new HashMap<>();
  private final ServerBossEvent bar;

  /** Where a raider was, at which age of the wave, when it last got on or saw its foe. */
  private record Halt(Vec3 at, int since) {}

  Raid(Tier tier, BlockPos home, long started, float angle) {
    this(UUID.randomUUID(), tier, home, started, angle, 0, 0, WARNING, 0, 0, List.of());
  }

  private Raid(
      UUID id,
      Tier tier,
      BlockPos home,
      long started,
      float angle,
      int wave,
      int waveSize,
      int pause,
      int age,
      int deserted,
      List<UUID> raiders) {
    this.id = id;
    this.tier = tier;
    this.home = home;
    this.started = started;
    this.angle = angle;
    this.wave = wave;
    this.waveSize = waveSize;
    this.pause = pause;
    this.age = age;
    this.deserted = deserted;
    this.raiders.addAll(raiders);
    RaidKind kind = RaidKind.of(tier);
    this.bar =
        new ServerBossEvent(
            UUID.randomUUID(),
            Component.empty(),
            kind == null ? BossBarColor.RED : kind.bar(),
            BossBarOverlay.PROGRESS);
  }

  void warn(ServerLevel level, RaidKind kind) {
    List<ServerPlayer> players = players(level, player -> true);
    tell(players, kind.warning());
    blowHorn(level, players);
  }

  /** Runs one tick and says whether the raid is over. */
  boolean tick(ServerLevel level) {
    RaidKind kind = RaidKind.of(tier);
    if (kind == null || level.getDifficulty() == Difficulty.PEACEFUL) {
      return true;
    }
    List<ServerPlayer> players = players(level, player -> true);
    long clock = level.getOverworldClockTime();
    if (clock < started || Math.floorDiv(clock, DAY) > Math.floorDiv(started, DAY)) {
      tell(players, Component.translatable("raid.mineheim_wilds.dawn"));
      return true;
    }
    List<ServerPlayer> living = players(level, ServerPlayer::isAlive);
    if (living.isEmpty()) {
      if (!players.isEmpty()) {
        tell(players, Component.translatable("raid.mineheim_wilds.lost"));
        return true;
      }
      showBar(kind, players);
      return ++deserted >= GIVE_UP;
    }
    deserted = 0;
    age++;
    if (pause > 1) {
      pause--;
    } else if (pause == 1) {
      if (!callWave(level, kind, living)) {
        if (age >= GIVE_UP) {
          tell(players, Component.translatable("raid.mineheim_wilds.no_way"));
          return true;
        }
        pause = RETRY;
      }
    } else if (raiders.isEmpty()) {
      if (wave >= kind.waves().size()) {
        win(level, living);
        return true;
      }
      pause = PAUSE;
      age = 0;
    } else {
      fight(level, living);
    }
    showBar(kind, players);
    return false;
  }

  void end(ServerLevel level) {
    bar.removeAllPlayers();
    for (UUID raider : Set.copyOf(raiders)) {
      if (level.getEntity(raider) instanceof Mob mob) {
        RaidMobs.vanish(level, mob);
      }
    }
  }

  private List<ServerPlayer> players(ServerLevel level, Predicate<ServerPlayer> wanted) {
    Vec3 center = Vec3.atCenterOf(home);
    return level.getPlayers(player ->
        !player.isSpectator()
            && player.position().closerThan(center, RANGE)
            && wanted.test(player));
  }

  private static List<ServerPlayer> fighters(List<ServerPlayer> players) {
    return players.stream().filter(player -> !player.isCreative()).toList();
  }

  private boolean callWave(ServerLevel level, RaidKind kind, List<ServerPlayer> living) {
    BlockPos muster = Muster.find(level, living, angle, Muster.REACH).orElse(null);
    if (muster == null) {
      return false;
    }
    RaidKind.Wave next = kind.waves().get(wave);
    wave++;
    int players = Math.clamp(fighters(living).size(), 1, MOST_PLAYERS_COUNTED);
    int size = Math.round(next.size() * (1 + players) / 2.0F);
    for (int i = 0; i < size; i++) {
      boolean leads = i == 0;
      Mob mob =
          RaidMobs.spawn(
              level,
              leads ? kind.bearer() : next.pick(level.getRandom(), kind.bearer()),
              leads ? muster : Muster.beside(level, muster),
              id,
              tier);
      if (leads && mob != null) {
        RaidMobs.giveBanner(mob, kind.banner(), wave == kind.waves().size());
      }
    }
    halts.clear();
    waveSize = raiders.size();
    pause = 0;
    age = 0;
    angle = (float) Math.atan2(muster.getZ() - home.getZ(), muster.getX() - home.getX());
    blowHorn(level, living);
    // The next one comes from another side.
    angle += (float) (Math.PI * (0.5 + level.getRandom().nextFloat()));
    return true;
  }

  private void fight(ServerLevel level, List<ServerPlayer> living) {
    if (age % 20 == 0) {
      List<ServerPlayer> fighters = fighters(living);
      for (UUID raider : raiders) {
        if (level.getEntity(raider) instanceof Mob mob) {
          RaidMobs.direct(mob, fighters, home);
          mob.setGlowingTag(age >= STRAGGLING);
        }
      }
    }
    if (age % 200 == 0) {
      gather(level, living);
    }
  }

  /** Brings back raiders that lost their way, and stops counting those that are gone. */
  private void gather(ServerLevel level, List<ServerPlayer> living) {
    int farthest = age < STRAGGLING ? Muster.FARTHEST + 8 : Muster.NEAREST;
    for (UUID raider : raiders) {
      if (level.getEntity(raider) instanceof Mob mob) {
        if (living.stream().noneMatch(player -> player.closerThan(mob, farthest))) {
          bringBack(level, living, mob, Muster.REACH);
        } else if (stuck(mob)) {
          // Only to where the whole way is open. At a home without one it waits outside.
          bringBack(level, living, mob, 0);
        }
      }
    }
    // After a restart the raiders arrive a little later than the raid.
    Set<UUID> now =
        raiders.stream()
            .filter(raider -> level.getEntity(raider) == null)
            .collect(Collectors.toSet());
    raiders.removeIf(raider -> now.contains(raider) && missing.contains(raider));
    missing = now;
  }

  private boolean stuck(Mob mob) {
    Halt halt = halts.get(mob.getUUID());
    LivingEntity target = mob.getTarget();
    boolean halted =
        halt != null
            && mob.position().closerThan(halt.at, 4)
            && (target == null || !mob.hasLineOfSight(target));
    if (halted && age - halt.since < STUCK) {
      return false;
    }
    halts.put(mob.getUUID(), new Halt(mob.position(), age));
    return halted;
  }

  private static void bringBack(ServerLevel level, List<ServerPlayer> living, Mob mob, int reach) {
    float angle = level.getRandom().nextFloat() * (float) (Math.PI * 2);
    Muster.find(level, living, angle, reach)
        .ifPresent(spot -> {
          mob.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
          // The way may lead to another player than the one it was after.
          mob.setTarget(null);
        });
  }

  private void win(ServerLevel level, List<ServerPlayer> living) {
    tell(living, Component.translatable("raid.mineheim_wilds.won"));
    ResourceKey<LootTable> spoils =
        ResourceKey.create(
            Registries.LOOT_TABLE, MineheimWilds.id("gameplay/raid/" + tier.getSerializedName()));
    for (ServerPlayer player : fighters(living)) {
      player.dropFromGiftLootTable(level, spoils, player::spawnAtLocation);
      ExperienceOrb.award(level, player.position(), 20 + 10 * tier.ordinal());
    }
  }

  private void showBar(RaidKind kind, List<ServerPlayer> players) {
    if (wave == 0) {
      bar.setName(kind.name());
      bar.setProgress(1 - (float) pause / WARNING);
    } else {
      bar.setName(
          Component.translatable(
              "raid.mineheim_wilds.wave", kind.name(), wave, kind.waves().size(), raiders.size()));
      bar.setProgress(
          pause > 0
              ? 1 - (float) pause / PAUSE
              : Math.min(1, (float) raiders.size() / Math.max(1, waveSize)));
    }
    for (ServerPlayer player : List.copyOf(bar.getPlayers())) {
      if (!players.contains(player)) {
        bar.removePlayer(player);
      }
    }
    players.forEach(bar::addPlayer);
  }

  private static void tell(List<ServerPlayer> players, Component message) {
    for (ServerPlayer player : players) {
      player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
      player.connection.send(new ClientboundSetSubtitleTextPacket(message));
      player.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
    }
  }

  /** A war horn and a goat horn an octave apart, heard from the side the raiders come from. */
  private void blowHorn(ServerLevel level, List<ServerPlayer> players) {
    for (ServerPlayer player : players) {
      Vec3 from = player.position().add(Math.cos(angle) * 13, 0, Math.sin(angle) * 13);
      for (ClientboundSoundPacket sound :
          List.of(
              new ClientboundSoundPacket(
                  SoundEvents.RAID_HORN,
                  SoundSource.HOSTILE,
                  from.x,
                  from.y,
                  from.z,
                  64,
                  0.8F,
                  level.getRandom().nextLong()),
              new ClientboundSoundPacket(
                  SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2),
                  SoundSource.HOSTILE,
                  from.x,
                  from.y,
                  from.z,
                  4,
                  0.6F,
                  level.getRandom().nextLong()))) {
        player.connection.send(sound);
      }
    }
  }
}
